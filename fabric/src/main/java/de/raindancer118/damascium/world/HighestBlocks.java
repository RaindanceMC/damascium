package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Looks for the highest block of each column that counts for a height map, for several maps at once. Goes down through whole sections and
 * asks about every kind of block only once, instead of about every single one. Theorem 36 of docs/proof/world.md.
 */
public final class HighestBlocks {
	public interface Listener {
		/** @param map its place in the list of types */
		void found(int map, int x, int y, int z);
	}

	private static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(Heightmap.class, "damascium$search")
			&& !ForeignMixins.isIn(ProtoChunk.class);
	private static final int SIDE = 16;
	/** Larger palettes are the global one. */
	private static final int MAX_PALETTE_SIZE = 256;

	private final List<Heightmap.Types> types;
	private final Listener listener;
	private final int[] blocks = new int[SIDE * SIDE * SIDE];
	/** The maps that still miss each column, as bits. */
	private final int[] missing = new int[SIDE * SIDE];
	private int columnsLeft = SIDE * SIDE;

	private HighestBlocks(List<Heightmap.Types> types, Listener listener) {
		this.types = types;
		this.listener = listener;
		Arrays.fill(missing, (1 << types.size()) - 1);
	}

	/** @return whether this chunk has nothing but the blocks of its sections */
	public static boolean isPossible(ChunkAccess chunk) {
		return IS_UNCHANGED && chunk.getClass() == ProtoChunk.class;
	}

	/** @param listener is not told about columns in which nothing counts */
	public static void find(ChunkAccess chunk, List<Heightmap.Types> types, Listener listener) {
		var search = new HighestBlocks(types, listener);
		for (int i = chunk.getSectionsCount() - 1; i >= 0 && search.columnsLeft > 0; i--) {
			var section = chunk.getSection(i);
			if (!section.hasOnlyAir()) {
				search.look(section, SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i)));
			}
		}
	}

	private void look(LevelChunkSection section, int bottom) {
		var data = section.getStates().data;
		var palette = data.palette();
		int size = palette.getSize();
		var maps = size > MAX_PALETTE_SIZE ? null : new int[size];
		if (maps != null) {
			Arrays.setAll(maps, number -> maps(palette.valueFor(number)));
			if (Arrays.stream(maps).allMatch(map -> map == 0)) {
				return;
			}
		}
		data.storage().unpack(blocks);
		for (int y = SIDE - 1; y >= 0 && columnsLeft > 0; y--) {
			for (int column = 0; column < SIDE * SIDE; column++) {
				if (missing[column] != 0) {
					int block = blocks[y * SIDE * SIDE + column];
					int found = missing[column] & (maps == null ? maps(palette.valueFor(block)) : maps[block]);
					if (found != 0) {
						found(found, column, bottom + y);
					}
				}
			}
		}
	}

	/** @return for which maps a block counts, as bits */
	private int maps(BlockState block) {
		int maps = 0;
		if (!block.is(Blocks.AIR)) {
			for (int i = 0; i < types.size(); i++) {
				maps |= types.get(i).isOpaque().test(block) ? 1 << i : 0;
			}
		}
		return maps;
	}

	private void found(int maps, int column, int y) {
		for (int i = 0; i < types.size(); i++) {
			if ((maps >> i & 1) != 0) {
				listener.found(i, column % SIDE, y, column / SIDE);
			}
		}
		missing[column] &= ~maps;
		if (missing[column] == 0) {
			columnsLeft--;
		}
	}
}
