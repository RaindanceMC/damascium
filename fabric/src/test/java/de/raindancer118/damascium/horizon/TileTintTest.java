package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class TileTintTest {
	private static final int SIDE = TileKey.SIDE;

	private final Random random = new Random(11);
	private final int[] palette = random.ints(20, 0, 1 << 24).toArray();
	private final TileTint tint = new TileTint((kind, biome, x, z) -> palette[biome + kind]);

	private Columns columns(int biomes, int unknown) {
		var to = new Columns.Writer(SIDE);
		int scale = 1 + random.nextInt(8);
		int first = random.nextInt(4);
		for (int i = 0; i < SIDE * SIDE; i++) {
			boolean isUnknown = unknown > 0 && random.nextInt(unknown) == 0;
			to.endColumn(isUnknown ? Columns.UNKNOWN : first + (i % SIDE / scale + i / SIDE / scale) % biomes);
		}
		return to.finish();
	}

	/** Like Minecraft, which rounds down the mean of the numbers in the square around each block. */
	@Test
	void blendsTheSquareAroundEachColumn() {
		for (int round = 0; round < 10; round++) {
			var tile = columns(1 + random.nextInt(4), 0);
			int level = random.nextInt(4);
			int radius = random.nextInt(8);
			int cells = radius >> level;
			tint.open(TileKey.of(level, -3, 5), tile, new Columns[4], radius);
			int kind = random.nextInt(TileTint.KINDS);
			for (int z = cells; z < SIDE - cells; z++) {
				for (int x = cells; x < SIDE - cells; x++) {
					assertEquals(mean(tile, kind, x, z, cells), tint.color(kind, z * SIDE + x));
				}
			}
		}
	}

	private int mean(Columns tile, int kind, int x, int z, int radius) {
		var sums = new int[3];
		int count = 0;
		for (int nextZ = z - radius; nextZ <= z + radius; nextZ++) {
			for (int nextX = x - radius; nextX <= x + radius; nextX++, count++) {
				for (int i = 0; i < 3; i++) {
					sums[i] += palette[tile.biome(nextZ * SIDE + nextX) + kind] >> 8 * i & 0xFF;
				}
			}
		}
		return sums[0] / count | sums[1] / count << 8 | sums[2] / count << 16;
	}

	@Test
	void bothSidesOfABorderMeetInTheSameColors() {
		var west = columns(1, 0);
		var east = columns(1, 0);
		tint.open(TileKey.of(0, 0, 0), west, new Columns[] {null, null, null, east}, 2);
		int last = tint.color(0, 20 * SIDE + SIDE - 1);
		assertEquals(mix(palette[west.biome(0)], 3, palette[east.biome(0)], 2), last);
		tint.open(TileKey.of(0, 1, 0), east, new Columns[] {null, null, west, null}, 2);
		assertEquals(mix(palette[west.biome(0)], 2, palette[east.biome(0)], 3), tint.color(0, 20 * SIDE));
	}

	private static int mix(int first, int firstCount, int second, int secondCount) {
		int all = 0;
		for (int shift = 0; shift < 24; shift += 8) {
			int sum = firstCount * (first >> shift & 0xFF) + secondCount * (second >> shift & 0xFF);
			all |= sum / (firstCount + secondCount) << shift;
		}
		return all;
	}

	@Test
	void whatNobodyKnowsDoesNotDarkenTheRest() {
		var tile = columns(1, 5);
		int biome = 0;
		while (!tile.isKnown(biome)) {
			biome++;
		}
		tint.open(TileKey.of(0, 0, 0), tile, new Columns[4], 3);
		for (int column = 0; column < SIDE * SIDE; column++) {
			if (tile.isKnown(column)) {
				assertEquals(palette[tile.biome(biome) + 1], tint.color(1, column));
			}
		}
	}
}
