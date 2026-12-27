package de.raindancer118.damascium.horizon;

import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A chunk as Distant Horizons gives it away: columns of blocks, each with the same ones in one piece. A piece only comes with the light of
 * the cell right above it, so how bright it is at the bottom of a sea comes with the sand there.
 */
final class BorrowedChunk implements ChunkScan.Blocks {
	/** @param bottom the height of the lowest blocks */
	record World(Registry<Biome> biomes, int bottom, int height) {}

	private static final int SIDE = ChunkScan.SIDE;
	private static final int OPEN_SKY = 0xF0;
	private static final int MOST_LIGHT = 15;

	private final int height;
	private final int[] states;
	private final byte[] lights;
	private final int[] biomes = new int[SIDE * SIDE];
	/** Of the column that is being filled, with one more cell above the world. */
	private final int[] lit;
	private final BitSet isLit;

	private BorrowedChunk(int height) {
		this.height = height;
		states = new int[SIDE * SIDE * height];
		lights = new byte[states.length];
		lit = new int[height + 1];
		isLit = new BitSet(lit.length);
	}

	/** @return empty if not all of it is there */
	static Optional<ChunkScan.Blocks> of(DhApiTerrainDataPoint[][][] columns, World world) {
		var chunk = new BorrowedChunk(world.height);
		for (int column = 0; column < SIDE * SIDE; column++) {
			var points = columns.length < SIDE ? null : columns[column % SIDE][column / SIDE];
			if (points == null || points.length == 0) {
				return Optional.empty();
			}
			Arrays.fill(chunk.lit, OPEN_SKY);
			chunk.isLit.clear();
			int highest = Integer.MIN_VALUE;
			for (var point : points) {
				chunk.add(column, point, world);
				if (!point.blockStateWrapper.isAir() && point.topYBlockPos > highest
						&& point.biomeWrapper.getWrappedMcObject() instanceof Holder<?> biome) {
					highest = point.topYBlockPos;
					chunk.biomes[column] = world.biomes.getId((Biome) biome.value());
				}
			}
			chunk.spreadLight(column);
		}
		return Optional.of(chunk);
	}

	private void add(int column, DhApiTerrainDataPoint point, World world) {
		int state = !point.blockStateWrapper.isAir() && point.blockStateWrapper.getWrappedMcObject() instanceof BlockState block
				? Block.getId(block)
				: 0;
		int end = Math.min(height, point.topYBlockPos - world.bottom);
		for (int y = Math.max(0, point.bottomYBlockPos - world.bottom); y < end; y++) {
			states[y * SIDE * SIDE + column] = state;
		}
		if (end >= 0) {
			lit[end] = point.skyLightLevel << 4 | point.blockLightLevel;
			isLit.set(end);
		}
	}

	/** Between two cells whose light is known it is at least what Minecraft would let through air or water from either of them. */
	private void spreadLight(int column) {
		int highest = isLit.length() - 1;
		for (int y = highest - 1; y >= 0; y--) {
			if (!isLit.get(y)) {
				boolean isAir = states[y * SIDE * SIDE + column] == 0;
				lit[y] = isAir && lit[y + 1] >> 4 == MOST_LIGHT ? OPEN_SKY | weaker(lit[y + 1]) & 0xF : weaker(lit[y + 1]);
			}
		}
		for (int y = 1; y < highest; y++) {
			if (!isLit.get(y)) {
				lit[y] = brighter(lit[y], weaker(lit[y - 1]));
			}
		}
		for (int y = 0; y < height; y++) {
			lights[y * SIDE * SIDE + column] = (byte) lit[y];
		}
	}

	/** @return the light one block further */
	private static int weaker(int light) {
		return Math.max(0, (light >> 4) - 1) << 4 | Math.max(0, (light & 0xF) - 1);
	}

	private static int brighter(int light, int other) {
		return Math.max(light >> 4, other >> 4) << 4 | Math.max(light & 0xF, other & 0xF);
	}

	@Override
	public int height() {
		return height;
	}

	@Override
	public int state(int x, int y, int z) {
		return states[(y * SIDE + z) * SIDE + x];
	}

	@Override
	public int light(int x, int y, int z) {
		return lights[(y * SIDE + z) * SIDE + x] & 0xFF;
	}

	@Override
	public int biome(int x, int y, int z) {
		return biomes[z * SIDE + x];
	}

	@Override
	public boolean isSky(int section) {
		return false;
	}
}
