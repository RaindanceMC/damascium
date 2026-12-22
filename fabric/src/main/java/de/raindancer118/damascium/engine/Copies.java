package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/** What the workers read instead of the world. A section belongs to 27 of their jobs, one copy serves all of them. See docs/PROOF.md, lemma 19 */
final class Copies {
	/** About 12 MB. Enough for everything around the sections that come next, up to a distance of 32 chunks. */
	static final int MOST = 4096;

	/** @param changes how many the section had seen when it was copied */
	private record Kept(PalettedContainer<BlockState> of, int changes, Packed copy) {
	}

	private final Long2ObjectLinkedOpenHashMap<Kept> blocks = new Long2ObjectLinkedOpenHashMap<>();
	/** Only for one frame, nothing says when they change. */
	private final Long2ObjectOpenHashMap<Map<BlockPos, BlockEntity>> blockEntities = new Long2ObjectOpenHashMap<>();

	Packed of(long place, PalettedContainer<BlockState> section) {
		int changes = ((Counted) section).damascium$changes();
		var kept = blocks.getAndMoveToLast(place);
		if (kept != null && kept.of == section && kept.changes == changes) {
			return kept.copy;
		}
		var copy = Packed.copy(section);
		blocks.putAndMoveToLast(place, new Kept(section, changes, copy));
		if (blocks.size() > MOST) {
			blocks.removeFirst();
		}
		return copy;
	}

	Map<BlockPos, BlockEntity> blockEntities(LevelChunk chunk) {
		if (chunk.getBlockEntities().isEmpty()) {
			return Map.of();
		}
		long place = chunk.getPos().toLong();
		var copy = blockEntities.get(place);
		if (copy == null) {
			blockEntities.put(place, copy = Map.copyOf(chunk.getBlockEntities()));
		}
		return copy;
	}

	/** Somebody wants to see it drawn again. Usually it has counted the reason itself, but a mod may write past it. */
	void changed(long place) {
		blocks.remove(place);
	}

	void nextFrame() {
		blockEntities.clear();
	}

	void clear() {
		blocks.clear();
		blocks.trim(64);
		blockEntities.clear();
	}
}
