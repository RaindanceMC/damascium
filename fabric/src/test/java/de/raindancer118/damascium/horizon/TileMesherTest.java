package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.FarFaces;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Compares the faces with a search through all cells. See docs/proof/horizon.md, 4. */
class TileMesherTest {
	private static final int SIDE = 16;
	private static final int HEIGHT = 24;
	private static final int[][] STEPS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
	private static final int VOID = 0xF0;

	/** One side of one cell. */
	private record Spot(int side, int x, int y, int z) {}

	private record Look(int color, int texture, int material, int light) {}

	private static final TileMesher.Looks LOOKS = new TileMesher.Looks() {
		@Override
		public int color(long run, int column, int side, int shade) {
			return -1 << 24 | shade << 20 | Run.look(run) << 16 | Math.min(side, 2) << 8 | column % 5;
		}

		@Override
		public int material(long run, int side) {
			return Run.look(run);
		}

		@Override
		public int texture(long run, int side) {
			return 0xFFF0 - 8 * Run.look(run) + side;
		}
	};

	/** @return what each side of a cell looks like */
	private static Map<Spot, Look> spots(FarFaces faces, int scale) {
		var spots = new HashMap<Spot, Look>();
		var data = faces.data();
		for (int face = 0; face < faces.count(); face++) {
			int[] low = {1 << 16, 1 << 16, 1 << 16};
			int[] high = {0, 0, 0};
			for (int corner = 0; corner < 4; corner++) {
				for (int axis = 0; axis < 3; axis++) {
					int place = data.getShort(face * 64 + corner * 16 + 2 * axis) & 0xFFFF;
					assertEquals(0, place % scale);
					low[axis] = Math.min(low[axis], place / scale);
					high[axis] = Math.max(high[axis], place / scale);
				}
			}
			int side = data.get(face * 64 + 13);
			int axis = side < 2 ? 1 : side < 4 ? 2 : 0;
			assertEquals(low[axis], high[axis]);
			low[axis] -= side % 2;
			high[axis] += 1 - side % 2;
			var look = new Look(data.getInt(face * 64 + 8), data.getShort(face * 64 + 14) & 0xFFFF, data.get(face * 64 + 12), data.get(face * 64 + 6) & 0xFF);
			for (int x = low[0]; x < high[0]; x++) {
				for (int y = low[1]; y < high[1]; y++) {
					for (int z = low[2]; z < high[2]; z++) {
						assertNull(spots.put(new Spot(side, x, y, z), look), "twice");
					}
				}
			}
		}
		return spots;
	}

	/** @return how light it is in an empty cell, which is what the next run below it says */
	private static int light(Columns columns, int x, int y, int z) {
		for (int below = y - 1; below >= 0; below--) {
			long run = Cells.run(columns, x, below, z);
			if (run != 0) {
				return Run.light(run);
			}
		}
		return VOID;
	}

	/** Of the water that somebody looks through. */
	private static int lightInWater(Columns columns, int x, int y, int z) {
		long water = Cells.run(columns, x, y, z);
		return light(columns, x, Run.bottom(water), z);
	}

	@Test
	void showsExactlyWhereSomethingEnds() {
		var random = new Random(4);
		for (int round = 0; round < 40; round++) {
			int level = random.nextInt(4);
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, level, new Columns[4], false);
			var solid = spots(mesher.solid, 1 << level);
			var clear = spots(mesher.clear, 1 << level);
			for (int i = 0; i < SIDE * SIDE * HEIGHT * 6; i++) {
				check(tile, new Spot(i % 6, i / 6 % SIDE, i / 6 / SIDE / SIDE, i / 6 / SIDE % SIDE), 1 << level, solid, clear);
			}
			assertTrue(solid.keySet().stream().allMatch(TileMesherTest::isAtEdge), "shows sides of nothing");
			assertTrue(clear.isEmpty(), "water has sides at the edge");
		}
	}

	private static boolean isAtEdge(Spot spot) {
		return spot.side == 2 && spot.z == 0 || spot.side == 3 && spot.z == SIDE - 1 || spot.side == 4 && spot.x == 0
				|| spot.side == 5 && spot.x == SIDE - 1;
	}

	private static void check(Columns tile, Spot spot, int scale, Map<Spot, Look> solid, Map<Spot, Look> clear) {
		if (isAtEdge(spot)) {
			return;
		}
		int[] step = STEPS[spot.side];
		long run = Cells.run(tile, spot.x, spot.y, spot.z);
		int nextY = spot.y + step[1];
		long next = Cells.run(tile, spot.x + step[0], nextY, spot.z + step[2]);
		boolean isFloor = nextY < 0;
		boolean isClear = run != 0 && Run.isClear(run);
		boolean isShown = run != 0 && !isFloor && (next == 0 || Run.isClear(next) && !isClear);
		var look = (isClear ? clear : solid).remove(spot);
		assertEquals(isShown, look != null, () -> spot + " of " + run + " next to " + next);
		if (!isShown) {
			return;
		}
		assertEquals(Run.look(run), look.material);
		assertEquals(LOOKS.texture(run, spot.side), look.texture);
		assertEquals(LOOKS.color(run, spot.z * SIDE + spot.x, spot.side, shade(tile, spot, run, scale)), look.color);
		int light = spot.side == FarFaces.UP ? Run.light(run)
				: next == 0 ? light(tile, spot.x + step[0], nextY, spot.z + step[2])
						: spot.side == FarFaces.DOWN ? Run.light(next)
								: lightInWater(tile, spot.x + step[0], nextY, spot.z + step[2]);
		assertEquals(light, look.light, () -> spot.toString());
	}

	private static int shade(Columns tile, Spot spot, long run, int scale) {
		if (spot.side <= FarFaces.UP) {
			return spot.side == FarFaces.UP ? Run.shade(run) : 0;
		}
		int x = spot.x + STEPS[spot.side][0];
		int z = spot.z + STEPS[spot.side][2];
		long next = Cells.run(tile, x, spot.y, z);
		int low = spot.y;
		while (low > Run.bottom(run) && Cells.run(tile, x, low - 1, z) == next) {
			low--;
		}
		int high = spot.y + 1;
		while (high < Run.top(run) && Cells.run(tile, x, high, z) == next) {
			high++;
		}
		long ground = low == 0 ? 0 : Cells.run(tile, x, low - 1, z);
		boolean isOnGround = next == 0 && ground != 0 && !Run.isClear(ground) && !Run.isClear(run);
		return Math.max(Run.shade(run), isOnGround ? Math.round(7 / 3F / (scale * (high - low))) : 0);
	}

	/** Whoever looks across the edge from anywhere above the ground on either side sees a wall wherever there is something solid. */
	@Test
	void edgesAreClosedDownToTheLowestOpening() {
		var random = new Random(5);
		for (int round = 0; round < 40; round++) {
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var neighbours = new Columns[4];
			for (int i = 0; i < 4; i++) {
				neighbours[i] = Cells.columns(random, SIDE, HEIGHT);
			}
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, 0, neighbours, false);
			var solid = spots(mesher.solid, 1);
			var clear = spots(mesher.clear, 1);
			for (int side = 2; side < 6; side++) {
				checkEdge(tile, neighbours[side - 2], side, solid);
				checkLightAtEdge(tile, neighbours[side - 2], side, solid, clear);
			}
		}
	}

	private static void checkEdge(Columns tile, Columns next, int side, Map<Spot, Look> solid) {
		for (int place = 0; place < SIDE; place++) {
			int x = side == 4 ? 0 : side == 5 ? SIDE - 1 : place;
			int z = side == 2 ? 0 : side == 3 ? SIDE - 1 : place;
			int lowest = HEIGHT;
			for (int other = 0; other < SIDE; other++) {
				for (int y = 0; y < HEIGHT; y++) {
					long own = Cells.run(tile, side < 4 ? other : x, y, side < 4 ? z : other);
					long theirs = Cells.run(next, side < 4 ? other : SIDE - 1 - x, y, side < 4 ? SIDE - 1 - z : other);
					if (own == 0 || theirs == 0 || Run.isClear(own) || Run.isClear(theirs)) {
						lowest = Math.min(lowest, y);
						break;
					}
				}
			}
			for (int y = lowest; y < HEIGHT; y++) {
				long run = Cells.run(tile, x, y, z);
				assertEquals(run != 0 && !Run.isClear(run), solid.containsKey(new Spot(side, x, y, z)));
			}
		}
	}

	/** Wherever the next tile has the same level, both look like one. */
	private static void checkLightAtEdge(Columns tile, Columns next, int side, Map<Spot, Look> solid, Map<Spot, Look> clear) {
		for (int i = 0; i < SIDE * HEIGHT; i++) {
			int place = i % SIDE;
			int y = i / SIDE;
			int x = side == 4 ? 0 : side == 5 ? SIDE - 1 : place;
			int z = side == 2 ? 0 : side == 3 ? SIDE - 1 : place;
			int nextX = side < 4 ? place : SIDE - 1 - x;
			int nextZ = side < 4 ? SIDE - 1 - z : place;
			long own = Cells.run(tile, x, y, z);
			long theirs = Cells.run(next, nextX, y, nextZ);
			boolean isClear = own != 0 && Run.isClear(own);
			var spot = new Spot(side, x, y, z);
			assertEquals(isClear && theirs == 0, clear.containsKey(spot));
			if (own != 0 && (theirs == 0 || Run.isClear(theirs) && !isClear)) {
				int light = theirs == 0 ? light(next, nextX, y, nextZ) : lightInWater(next, nextX, y, nextZ);
				assertEquals(light, (isClear ? clear : solid).get(spot).light, spot.toString());
			}
		}
	}

	/** Water stands as high as it did in blocks. */
	@Test
	void surfacesOfWaterLieBelowTheirCells() {
		for (int level = 0; level < 6; level++) {
			var to = new Columns.Writer(1);
			to.add(Run.of(2, 5, Cells.WATER, 3, 0xF0, 0, true));
			to.add(Run.of(0, 2, 1, 5, 0, 0, false));
			to.endColumn(0);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, to.finish(), level, new Columns[4], false);
			int[] heights = new int[2];
			for (int kind = 0; kind < 2; kind++) {
				var faces = kind == 0 ? mesher.solid : mesher.clear;
				for (int face = 0; face < faces.count(); face++) {
					heights[kind] = faces.data().get(face * 64 + 13) == FarFaces.UP ? faces.data().getShort(face * 64 + 2) : heights[kind];
				}
			}
			assertEquals(2 << level, heights[0]);
			assertEquals((5 << level) - 3 * (level < 4 ? 1 : level == 4 ? 2 : 4), heights[1]);
		}
	}

	@Test
	void facesEndWithTheirSectionIfTheyHaveTo() {
		var random = new Random(6);
		for (int level = 0; level < 6; level++) {
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, level, new Columns[4], false);
			var expected = spots(mesher.solid, 1 << level);
			mesher.mesh(LOOKS, tile, level, new Columns[4], true);
			assertEquals(expected, spots(mesher.solid, 1 << level));
			var data = mesher.solid.data();
			for (int face = 0; level <= 4 && face < mesher.solid.count(); face++) {
				int side = data.get(face * 64 + 13);
				for (int axis = 0; axis < 3; axis++) {
					boolean isAcross = side / 2 != (axis == 1 ? 0 : axis == 2 ? 1 : 2);
					int low = 1 << 16;
					int high = 0;
					for (int corner = 0; corner < 4; corner++) {
						int at = data.getShort(face * 64 + corner * 16 + 2 * axis) & 0xFFFF;
						low = Math.min(low, at);
						high = Math.max(high, at);
					}
					assertTrue(!isAcross || low >> 4 == high - 1 >> 4);
				}
			}
		}
	}
}
