package de.raindancer118.damascium.horizon;

import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A chunk as Distant Horizons gives it away: columns of blocks, each with the same ones in one piece. */
final class BorrowedChunk implements ChunkScan.Blocks {
	/** @param bottom the height of the lowest blocks */
	record World(Registry<Biome> biomes, int bottom, int height) {}

	private static final int SIDE = ChunkScan.SIDE;
	private static final int OPEN_SKY = 0xF0;

	private final int height;
	private final int[] states;
	private final byte[] lights;
	private final int[] biomes = new int[SIDE * SIDE];

	private BorrowedChunk(int height) {
		this.height = height;
		states = new int[SIDE * SIDE * height];
		lights = new byte[states.length];
		Arrays.fill(lights, (byte) OPEN_SKY);
	}

	/** @return empty if not all of it is there */
	static Optional<ChunkScan.Blocks> of(DhApiTerrainDataPoint[][][] columns, World world) {
		var chunk = new BorrowedChunk(world.height);
		for (int column = 0; column < SIDE * SIDE; column++) {
			var points = columns.length < SIDE ? null : columns[column % SIDE][column / SIDE];
			if (points == null || points.length == 0) {
				return Optional.empty();
			}
			int highest = Integer.MIN_VALUE;
			for (var point : points) {
				chunk.add(column, point, world);
				if (!point.blockStateWrapper.isAir() && point.topYBlockPos > highest
						&& point.biomeWrapper.getWrappedMcObject() instanceof Holder<?> biome) {
					highest = point.topYBlockPos;
					chunk.biomes[column] = world.biomes.getId((Biome) biome.value());
				}
			}
		}
		return Optional.of(chunk);
	}

	private void add(int column, DhApiTerrainDataPoint point, World world) {
		int state = !point.blockStateWrapper.isAir() && point.blockStateWrapper.getWrappedMcObject() instanceof BlockState block
				? Block.getId(block)
				: 0;
		byte light = (byte) (point.skyLightLevel << 4 | point.blockLightLevel);
		int end = Math.min(height, point.topYBlockPos - world.bottom);
		for (int y = Math.max(0, point.bottomYBlockPos - world.bottom); y < end; y++) {
			states[y * SIDE * SIDE + column] = state;
			lights[y * SIDE * SIDE + column] = light;
		}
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
