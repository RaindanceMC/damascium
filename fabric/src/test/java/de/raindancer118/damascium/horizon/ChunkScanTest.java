package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The rules are in docs/proof/horizon.md, 1. */
class ChunkScanTest {
	private static final int HEIGHT = 40;

	private static boolean isGap(Cells cells, int x, int y, int z) {
		int state = y < cells.height ? cells.state(x, y, z) : 0;
		return state == 0 || state == Cells.SNOW || state == Cells.GRASS;
	}

	/** Goes through the gap that a cell belongs to. */
	private static boolean seesTheSky(Cells cells, int x, int y, int z) {
		int low = y;
		while (low > 0 && isGap(cells, x, low - 1, z)) {
			low--;
		}
		for (int i = low; isGap(cells, x, i, z); i++) {
			if (i == cells.height || cells.light(x, i, z) >>> 4 > 0) {
				return true;
			}
		}
		return false;
	}

	private static boolean isBuried(Cells cells, int x, int y, int z) {
		boolean isBuried = x > 0 && x < 15 && z > 0 && z < 15 && y < cells.height - 1;
		for (int side = 0; isBuried && side < 6; side++) {
			int nextY = y + (side == 0 ? 1 : side == 1 ? -1 : 0);
			isBuried = nextY < 0 || cells.substance(cells.state(x + (side == 2 ? 1 : side == 3 ? -1 : 0), nextY,
					z + (side == 4 ? 1 : side == 5 ? -1 : 0))) == Substance.SOLID;
		}
		return isBuried && cells.substance(cells.state(x, y, z)) == Substance.SOLID;
	}

	@Test
	void everyBlockIsThereAndEveryGap() {
		var random = new Random(1);
		for (int round = 0; round < 40; round++) {
			boolean hasSky = round % 4 > 0;
			var cells = Cells.random(random, ChunkScan.SIDE, HEIGHT).grown(random);
			if (!hasSky) {
				cells.removeSky();
			}
			var columns = new ChunkScan(cells, hasSky, 0).scan(cells);
			for (int column = 0; column < 256; column++) {
				check(cells, columns, column % 16, column / 16, hasSky);
				checkPlants(cells, columns.plants, column % 16, column / 16, hasSky);
			}
		}
	}

	/** Block by block it is easy to see that the rules are followed, in strides it is not. */
	@Test
	void stridesComeToTheSameAsSingleBlocks() {
		var random = new Random(3);
		for (int round = 0; round < 300; round++) {
			boolean hasSky = round % 5 > 0;
			var cells = Cells.random(random, ChunkScan.SIDE, 1 + random.nextInt(90));
			if (round % 3 > 0) {
				cells.fillUp(random);
			}
			if (round % 2 > 0) {
				cells.grown(random);
			}
			if (!hasSky) {
				cells.removeSky();
			}
			if (round % 4 > 0) {
				cells.darken(random);
			}
			int sea = hasSky ? random.nextInt(cells.height + 10) : 0;
			var scan = new ChunkScan(cells, hasSky, sea);
			var expected = new PlainScan(cells, hasSky, sea).scan(cells);
			assertEquals(expected, scan.scan(cells), "round " + round);
			assertEquals(expected, scan.scan(cells), "round " + round + ", once more");
		}
	}

	private static void check(Cells cells, Columns columns, int x, int z, boolean hasSky) {
		for (int y = 0; y < cells.height; y++) {
			long run = Cells.run(columns, x, y, z);
			if (isGap(cells, x, y, z)) {
				assertEquals(0, run, "gap at " + x + " " + y + " " + z);
				continue;
			}
			int state = cells.state(x, y, z);
			assertEquals(isBuried(cells, x, y, z) ? Run.BURIED : cells.look(state), Run.look(run));
			assertEquals(cells.look(state) == Cells.WATER, Run.isClear(run));
			if (y + 1 == Run.top(run) && y + 1 < cells.height) {
				boolean isOpen = isGap(cells, x, y + 1, z);
				boolean isUnderWater = cells.look(cells.state(x, y + 1, z)) == Cells.WATER;
				int light = isOpen || isUnderWater ? cells.light(x, y + 1, z) : 0;
				boolean isLit = isOpen && hasSky && seesTheSky(cells, x, y + 1, z);
				assertEquals(isLit && light < 16 ? light + 16 : light, Run.light(run));
				assertTrue(!isOpen || !hasSky || isLit != Run.isDark(run));
				assertEquals(isOpen && cells.state(x, y + 1, z) == Cells.SNOW ? 1 : 0, Run.cover(run));
			}
		}
	}

	private static void checkPlants(Cells cells, Columns plants, int x, int z, boolean hasSky) {
		for (int y = 0; y < cells.height; y++) {
			int state = cells.state(x, y, z);
			int light = cells.light(x, y, z);
			boolean isSeen = light >>> 4 > 0 || state == Cells.KELP || !hasSky;
			long run = Cells.run(plants, x, y, z);
			assertEquals(isSeen ? cells.plant(state) : 0, Run.look(run));
			if (run != 0) {
				assertEquals(light >>> 4, Run.light(run) >>> 4, 2);
				assertEquals(light & 15, Run.light(run) & 15, 2);
			}
		}
	}

	/** Else it would be a new one at each depth. */
	@Test
	void kelpInDeepWaterBecomesFewRuns() {
		var cells = new Cells(ChunkScan.SIDE, HEIGHT);
		for (int y = 0; y < 30; y++) {
			cells.set(5, y, 5, Cells.KELP);
			cells.light(5, y, 5, Math.max(0, y - 14) << 4);
		}
		var plants = new ChunkScan(cells, true, 0).scan(cells).plants;
		assertEquals(6, plants.size());
		assertEquals(0xF0, Run.light(plants.run(0)));
		assertEquals(0, Run.light(plants.run(5)));
		assertEquals(15, Run.top(plants.run(5)));
	}

	@Test
	void runsGoFromTheTopToTheBottomAndAreAsLongAsTheyCanBe() {
		var random = new Random(2);
		for (int round = 0; round < 40; round++) {
			var cells = Cells.random(random, ChunkScan.SIDE, HEIGHT);
			var columns = new ChunkScan(cells, true, 0).scan(cells);
			for (int column = 0; column < 256; column++) {
				for (int i = columns.first(column) + 1; i < columns.end(column); i++) {
					assertTrue(Run.top(columns.run(i)) <= Run.bottom(columns.run(i - 1)));
					assertTrue(!Run.belongTogether(columns.run(i - 1), columns.run(i)));
				}
			}
		}
	}

	@Test
	void whatStandsAroundATopDarkensIt() {
		var cells = new Cells(ChunkScan.SIDE, HEIGHT);
		cells.set(5, 9, 5, 1);
		assertEquals(0, shade(cells));
		cells.set(4, 10, 5, 1);
		assertEquals(Math.round(7 * 2 / 12F), shade(cells));
		cells.set(6, 10, 6, 1);
		assertEquals(Math.round(7 * 3 / 12F), shade(cells));
		cells.set(5, 10, 4, Cells.WATER);
		assertEquals(Math.round(7 * 3 / 12F), shade(cells));
		for (int i = 0; i < 9; i++) {
			cells.set(4 + i % 3, 10, 4 + i / 3, i == 4 ? 0 : 1);
		}
		assertEquals(Run.MOST_SHADE, shade(cells));
		cells.set(5, 10, 5, 1);
		assertEquals(0, shade(cells));
	}

	private static int shade(Cells cells) {
		return Run.shade(Cells.run(new ChunkScan(cells, true, 0).scan(cells), 5, 9, 5));
	}

	@Test
	void theBiomeIsThatOfTheSurface() {
		var cells = new Cells(ChunkScan.SIDE, HEIGHT);
		cells.set(3, 20, 5, 1);
		cells.set(3, 10, 5, 2);
		assertEquals(1020, new ChunkScan(cells, true, 0).scan(cells).biome(5 * 16 + 3));
	}

	/** Rock with a flat hollow place full of these blocks, from 5 to 9. */
	private static Columns around(int state, int light, int roof, int sea) {
		var cells = new Cells(ChunkScan.SIDE, HEIGHT);
		for (int i = 0; i < 256 * HEIGHT; i++) {
			int y = i / 256;
			cells.set(i % 16, y, i / 16 % 16, y < 5 ? 1 : y < 10 ? state : y < 10 + roof ? 2 : 0);
			cells.light(i % 16, y, i / 16 % 16, y < 10 ? light : 0xF0);
		}
		return new ChunkScan(cells, true, sea).scan(cells);
	}

	/** @return the look of a block in the middle of it */
	private static int inside(int state, int light, int roof, int sea) {
		return Run.look(Cells.run(around(state, light, roof, sea), 0, 7, 5));
	}

	@Test
	void onlyDarkCavesDeepInTheGroundAreFilledUp() {
		for (int state : new int[] {0, Cells.WATER, Cells.KELP, Cells.SNOW}) {
			int left = state == Cells.KELP ? Cells.WATER : state == Cells.SNOW ? 0 : state;
			assertEquals(2, inside(state, 7, Caves.LEAST_ROOF, 10));
			assertEquals(left, inside(state, 0x17, Caves.LEAST_ROOF, 10), "some light from the sky");
			assertEquals(left, inside(state, 7, Caves.LEAST_ROOF - 1, 10), "only a platform");
			assertEquals(left, inside(state, 7, Caves.LEAST_ROOF, 9), "in a mountain");
		}
		assertNull(around(Cells.KELP, 7, Caves.LEAST_ROOF, 10).plants);
		assertNotNull(around(Cells.KELP, 7, Caves.LEAST_ROOF, 9).plants);
	}
}
