package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.PlainFace;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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

	/** @param shadows for each corner of the block how many fifths of the light the blocks around it take */
	private record Look(int color, int texture, int material, int light, List<Integer> shadows) {}

	private static final TileMesher.Looks LOOKS = new TileMesher.Looks() {
		@Override
		public int color(long run, int column, int side, int shade) {
			return -1 << 24 | shade << 20 | Run.look(run) << 16 | Math.min(side, 2) << 8 | column % 5;
		}

		@Override
		public boolean isSmooth() {
			return true;
		}

		@Override
		public int material(long run, int side) {
			return Run.look(run);
		}

		@Override
		public int texture(long run, int side) {
			return 0xFFF0 - 8 * Run.look(run) + side;
		}

		/** Kelp only is there from one side. */
		@Override
		public int sheets(long plant) {
			return Run.look(plant) == Cells.KELP ? ALONG_Z : ALONG_X | ALONG_Z;
		}

		@Override
		public int plantColor(long plant, int column) {
			return Run.look(plant) << 16 | column % 5;
		}

		@Override
		public int plantTexture(long plant) {
			return Run.look(plant);
		}
	};

	/** The same everywhere but for the block. */
	private static final TileMesher.Looks PLAIN = new TileMesher.Looks() {
		@Override
		public int color(long run, int column, int side, int shade) {
			return Run.look(run);
		}

		@Override
		public boolean isSmooth() {
			return false;
		}

		@Override
		public int material(long run, int side) {
			return 0;
		}

		@Override
		public int texture(long run, int side) {
			return 0;
		}

		@Override
		public int sheets(long plant) {
			return 0;
		}

		@Override
		public int plantColor(long plant, int column) {
			return 0;
		}

		@Override
		public int plantTexture(long plant) {
			return 0;
		}
	};

	/** @return where a face begins and ends along x, y and z. It has no extent along one of them */
	private static int[][] extent(PlainFace face) {
		boolean isLevel = face.side() <= FarFaces.UP;
		boolean isAlongX = face.side() <= FarFaces.SOUTH;
		return new int[][] {{face.x(), face.x() + (isAlongX ? face.along() : 0)}, {face.y(), face.y() + (isLevel ? 0 : face.across())},
			{face.z(), face.z() + (isLevel ? face.across() : isAlongX ? 0 : face.along())}};
	}

	/** @return what each side of a cell looks like */
	private static Map<Spot, Look> spots(FarFaces faces, int scale) {
		var spots = new HashMap<Spot, Look>();
		for (var face : PlainFace.of(faces)) {
			int[] low = new int[3];
			int[] high = new int[3];
			for (int axis = 0; axis < 3; axis++) {
				int[] ends = extent(face)[axis];
				assertEquals(0, (ends[0] | ends[1]) % scale);
				low[axis] = ends[0] / scale;
				high[axis] = ends[1] / scale;
			}
			int side = face.side();
			int axis = side < 2 ? 1 : side < 4 ? 2 : 0;
			int first = side < 4 ? 0 : 2;
			int second = side < 2 ? 2 : 1;
			int[] size = {high[first] - low[first], high[second] - low[second]};
			low[axis] -= side % 2;
			high[axis] += 1 - side % 2;
			for (int x = low[0]; x < high[0]; x++) {
				for (int y = low[1]; y < high[1]; y++) {
					for (int z = low[2]; z < high[2]; z++) {
						int[] place = {x, y, z};
						var look = new Look(face.color(), face.texture(), face.material(), face.light(),
								shadows(face.edges(), place[first] - low[first], place[second] - low[second], size));
						assertNull(spots.put(new Spot(side, x, y, z), look), "twice");
					}
				}
			}
		}
		return spots;
	}

	/** Like farDarkness in edges.glsl at the corners of a block in a face. */
	private static List<Integer> shadows(int edges, int x, int y, int[] size) {
		var shadows = new ArrayList<Integer>();
		for (int corner = 0; corner < 4; corner++) {
			int atX = x + (corner & 1);
			int atY = y + (corner >> 1);
			int[] near = {atX == 0 ? 1 : 0, atX == size[0] ? 1 : 0, atY == 0 ? 1 : 0, atY == size[1] ? 1 : 0};
			int dark = 0;
			for (int side = 0; side < 4; side++) {
				int across = near[side & 1] * near[2 + (side >> 1)];
				dark += 2 * near[side] * (edges >> side & 1)
						+ across * ((edges >> 4 + side & 1) - (edges >> (side & 1) & 1) - (edges >> 2 + (side >> 1) & 1));
			}
			shadows.add(dark);
		}
		return shadows;
	}

	/** What Minecraft does: each corner looks at two blocks beside the one in front, and across it unless both are solid. */
	private static List<Integer> shadowsOfMinecraft(Columns tile, Spot spot) {
		int[] step = STEPS[spot.side];
		var shadows = new ArrayList<Integer>();
		for (int corner = 0; corner < 4; corner++) {
			int first = 2 * (corner & 1) - 1;
			int second = (corner & 2) - 1;
			boolean isBeside = isSolid(tile, spot, step, first, 0);
			boolean isAbove = isSolid(tile, spot, step, 0, second);
			boolean isAcross = isBeside && isAbove || isSolid(tile, spot, step, first, second);
			shadows.add((isBeside ? 1 : 0) + (isAbove ? 1 : 0) + (isAcross ? 1 : 0));
		}
		return shadows;
	}

	private static boolean isSolid(Columns tile, Spot spot, int[] step, int first, int second) {
		int x = spot.x + step[0] + (spot.side < 4 ? first : 0);
		int y = spot.y + step[1] + (spot.side < 2 ? 0 : second);
		int z = spot.z + step[2] + (spot.side < 2 ? second : spot.side < 4 ? 0 : first);
		return isSolid(tile, x, y, z);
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

	/** Each block of water takes a step from the light of the sky, but there is always as much as at its bottom. */
	private static int lightInWater(Columns columns, int x, int y, int z, int scale) {
		long water = Cells.run(columns, x, y, z);
		int bottom = light(columns, x, Run.bottom(water), z);
		int blocksAbove = (Run.top(water) - 1 - y) * scale;
		int sky = (Run.light(water) >> 4) - blocksAbove - (scale + 1) / 2;
		return Math.max(sky, bottom >> 4) << 4 | bottom & 0xF;
	}

	@Test
	void showsExactlyWhereSomethingEnds() {
		var random = new Random(4);
		for (int round = 0; round < 40; round++) {
			int level = random.nextInt(4);
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, level, new Columns[4], TileMesher.UNLIMITED);
			var solid = spots(mesher.solid, 1 << level);
			var clear = spots(mesher.clear, 1 << level);
			for (int i = 0; i < SIDE * SIDE * HEIGHT * 6; i++) {
				check(tile, new Spot(i % 6, i / 6 % SIDE, i / 6 / SIDE / SIDE, i / 6 / SIDE % SIDE), 1 << level, solid, clear);
			}
			assertTrue(solid.keySet().stream().allMatch(TileMesherTest::isAtEdge), "shows sides of nothing");
			assertTrue(clear.isEmpty(), "water has sides at the edge");
		}
	}

	@Test
	void eachPlantBecomesItsSheets() {
		var random = new Random(7);
		for (int round = 0; round < 40; round++) {
			var tile = Cells.grown(Cells.columns(random, SIDE, HEIGHT), random, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, 0, new Columns[4], random.nextBoolean() ? TileMesher.UNLIMITED : TileMesher.inSections(0));
			var plants = spots(mesher.plants, 1);
			for (int i = 0; i < SIDE * SIDE * HEIGHT; i++) {
				int x = i % SIDE;
				int y = i / SIDE / SIDE;
				int z = i / SIDE % SIDE;
				long plant = Cells.run(tile.plants, x, y, z);
				for (int side : new int[] {FarFaces.SOUTH, FarFaces.EAST}) {
					var look = plants.remove(new Spot(side, x, y, z));
					boolean isThere = plant != 0 && (side == FarFaces.EAST || Run.look(plant) == Cells.GRASS);
					assertEquals(isThere
							? new Look(LOOKS.plantColor(plant, z * SIDE + x), Run.look(plant), 13, Run.light(plant), List.of(0, 0, 0, 0))
							: null, look);
				}
			}
			assertTrue(plants.isEmpty());
			mesher.mesh(LOOKS, tile, 1, new Columns[4], TileMesher.UNLIMITED);
			assertEquals(0, mesher.plants.count(), "coarser ones have none");
		}
	}

	/** The scan has already filled up the caves, which leaves out their walls. */
	@Test
	void cavesOnlyChangeWhatIsStored() {
		var random = new Random(11);
		int before = 0;
		int after = 0;
		for (int round = 0; round < 40; round++) {
			var cells = Cells.random(random, ChunkScan.SIDE, 60).fillUp(random).dry().darken(random);
			int sea = 20 + random.nextInt(40);
			var all = new ChunkScan(cells, true, 0).scan(cells);
			var some = new ChunkScan(cells, true, sea).scan(cells);
			assertEquals(inner(all, sea), inner(some, sea));
			before += all.size();
			after += some.size();
		}
		assertTrue(after < before, after + " of " + before);
	}

	/** Without the edges, where the other level may still show a cave that is almost not there. */
	private static Map<Spot, Look> inner(Columns chunk, int sea) {
		var mesher = new TileMesher(true, sea);
		mesher.mesh(LOOKS, chunk, 0, new Columns[4], TileMesher.UNLIMITED);
		var spots = spots(mesher.solid, 1);
		spots.keySet().removeIf(spot -> spot.side > FarFaces.UP && (spot.side <= FarFaces.SOUTH ? spot.z : spot.x) % (chunk.side - 1) == 0);
		return spots;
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
		int shade = scale == 1 ? 0 : shade(tile, spot, run, scale);
		assertEquals(LOOKS.color(run, spot.z * SIDE + spot.x, spot.side, shade), look.color);
		boolean hasShadows = scale == 1 && !isClear && spot.side != FarFaces.DOWN;
		assertEquals(hasShadows ? shadowsOfMinecraft(tile, spot) : List.of(0, 0, 0, 0), look.shadows, () -> spot.toString());
		int light = spot.side == FarFaces.UP ? Run.light(run)
				: next == 0 ? light(tile, spot.x + step[0], nextY, spot.z + step[2])
						: spot.side == FarFaces.DOWN ? Run.light(next)
								: lightInWater(tile, spot.x + step[0], nextY, spot.z + step[2], scale);
		assertEquals(light, look.light, () -> spot.toString());
	}

	private static int shade(Columns tile, Spot spot, long run, int scale) {
		if (spot.side <= FarFaces.UP) {
			return spot.side == FarFaces.UP ? Run.shade(run) : 0;
		}
		int x = spot.x + STEPS[spot.side][0];
		int z = spot.z + STEPS[spot.side][2];
		int low = spot.y;
		while (low > Run.bottom(run) && isSameBefore(tile, x, low, z, scale)) {
			low--;
		}
		int high = spot.y + 1;
		while (high < Run.top(run) && isSameBefore(tile, x, high, z, scale)) {
			high++;
		}
		if (Run.isClear(run)) {
			return 0;
		}
		int dark = 0;
		for (int y = low; y < high; y++) {
			for (int corner = 0; corner < 4; corner++) {
				int up = y + (corner & 2) - 1;
				int sideways = (corner & 1) * 2 - 1;
				int besideX = spot.side < 4 ? x + sideways : x;
				int besideZ = spot.side < 4 ? z : z + sideways;
				dark += isSolid(tile, x, up, z) ? 1 : 0;
				dark += isSolid(tile, besideX, y, besideZ) ? 1 : 0;
				dark += isSolid(tile, besideX, up, besideZ) ? 1 : 0;
			}
		}
		int own = Math.min(7, Math.round(7 * dark / (12F * scale * (high - low))));
		return Math.max(Run.shade(run), own);
	}

	/** Whether a side can go on here, since what is in front of it stays as it is and as light as it is. */
	private static boolean isSameBefore(Columns tile, int x, int y, int z, int scale) {
		long next = Cells.run(tile, x, y, z);
		return Cells.run(tile, x, y - 1, z) == next
				&& (next == 0 || lightInWater(tile, x, y - 1, z, scale) == lightInWater(tile, x, y, z, scale));
	}

	private static boolean isSolid(Columns tile, int x, int y, int z) {
		boolean isInside = x >= 0 && x < tile.side && y >= 0 && z >= 0 && z < tile.side;
		long run = isInside ? Cells.run(tile, x, y, z) : 0;
		return run != 0 && !Run.isClear(run);
	}

	/** Only at the corners of a tile nobody knows the block across. */
	@Test
	void edgesLookLikeTheMiddle() {
		var random = new Random(8);
		for (int round = 0; round < 20; round++) {
			var all = Cells.columns(random, 3 * SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, all, 0, new Columns[4], TileMesher.UNLIMITED);
			var expected = spots(mesher.solid, 1);
			var neighbours = new Columns[] {part(all, 1, 0), part(all, 1, 2), part(all, 0, 1), part(all, 2, 1)};
			mesher.mesh(LOOKS, part(all, 1, 1), 0, neighbours, TileMesher.UNLIMITED);
			var found = spots(mesher.solid, 1);
			expected.forEach((spot, look) -> {
				var own = new Spot(spot.side, spot.x - SIDE, spot.y, spot.z - SIDE);
				boolean isInside = own.x >= 0 && own.x < SIDE && own.z >= 0 && own.z < SIDE;
				boolean isAtCorner = own.x % (SIDE - 1) == 0 && own.z % (SIDE - 1) == 0;
				if (isInside && !isAtCorner && spot.side >= 2) {
					assertEquals(look.color >> 8, found.get(own).color >> 8, () -> own.toString());
					assertEquals(look.light, found.get(own).light);
				}
				if (isInside && !isAtCorner) {
					assertEquals(look.shadows, found.get(own).shadows, () -> own.toString());
				}
			});
		}
	}

	private static Columns part(Columns all, int x, int z) {
		var to = new Columns.Writer(SIDE);
		for (int i = 0; i < SIDE * SIDE; i++) {
			to.copyColumn(all, (z * SIDE + i / SIDE) * all.side + x * SIDE + i % SIDE);
		}
		return to.finish();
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
			mesher.mesh(LOOKS, tile, 0, neighbours, TileMesher.UNLIMITED);
			var solid = spots(mesher.solid, 1);
			var clear = spots(mesher.clear, 1);
			for (int side = 2; side < 6; side++) {
				checkEdge(tile, neighbours[side - 2], side, solid);
				checkLightAtEdge(tile, neighbours[side - 2], side, 1, solid, clear);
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
	private static void checkLightAtEdge(Columns tile, Columns next, int side, int scale, Map<Spot, Look> solid, Map<Spot, Look> clear) {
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
				int light = theirs == 0 ? light(next, nextX, y, nextZ) : lightInWater(next, nextX, y, nextZ, scale);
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
			mesher.mesh(LOOKS, to.finish(), level, new Columns[4], TileMesher.UNLIMITED);
			int[] heights = new int[2];
			for (int kind = 0; kind < 2; kind++) {
				var faces = kind == 0 ? mesher.solid : mesher.clear;
				heights[kind] = PlainFace.of(faces).stream().filter(face -> face.side() == FarFaces.UP).findAny().orElseThrow().y();
			}
			assertEquals(2 << level, heights[0]);
			assertEquals((5 << level) - 3 * (level < 4 ? 1 : level == 4 ? 2 : 4), heights[1]);
		}
	}

	@Test
	void facesEndWithTheirPartIfTheyHaveTo() {
		var random = new Random(8);
		for (int level = 2; level < 8; level++) {
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, Cells.columns(random, TileKey.SIDE, HEIGHT), level, new Columns[4], TileKey.SIDE / Parts.ALONG);
			int shift = 4 + level;
			for (var face : PlainFace.of(mesher.solid)) {
				for (int[] ends : extent(face)) {
					assertTrue(ends[0] == ends[1] || ends[0] >> shift == ends[1] - 1 >> shift, face.toString());
				}
			}
		}
	}

	@Test
	void facesEndWithTheirSectionIfTheyHaveTo() {
		var random = new Random(6);
		for (int level = 0; level < 6; level++) {
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, level, new Columns[4], TileMesher.UNLIMITED);
			var expected = spots(mesher.solid, 1 << level);
			mesher.mesh(LOOKS, tile, level, new Columns[4], TileMesher.inSections(level));
			var found = spots(mesher.solid, 1 << level);
			// Coarse ones also have sides that only show next to blocks
			found.keySet().removeIf(spot -> isHidden(tile, spot) && !expected.containsKey(spot));
			assertEquals(expected, found);
			for (var face : level <= 4 ? PlainFace.of(mesher.solid) : List.<PlainFace>of()) {
				for (int[] ends : extent(face)) {
					assertTrue(ends[0] == ends[1] || ends[0] >> 4 == ends[1] - 1 >> 4);
				}
			}
		}
	}

	/** Every edge on the sea costs time, most of them are less than a pixel apart. */
	@Test
	void surfacesOfWaterAreAsLargeAsAnyOther() {
		var to = new Columns.Writer(SIDE);
		for (int column = 0; column < SIDE * SIDE; column++) {
			to.add(Run.of(2, 5, Cells.WATER, 3, 0xF0, 0, true));
			to.add(Run.of(0, 2, 1, 5, 0, 0, false));
			to.endColumn(column);
		}
		var tile = to.finish();
		var mesher = new TileMesher(true, 0);
		for (int level = 0; level < 3; level++) {
			mesher.mesh(PLAIN, tile, level, new Columns[4], TileMesher.inSections(level));
			assertEquals(1 << 2 * level, tops(mesher.clear), "level " + level);
			assertEquals(1 << 2 * level, tops(mesher.solid), "level " + level);
		}
	}

	private static long tops(FarFaces faces) {
		return PlainFace.of(faces).stream().filter(face -> face.side() == FarFaces.UP).count();
	}

	private static boolean isHidden(Columns tile, Spot spot) {
		return isSolid(tile, spot, STEPS[spot.side], 0, 0);
	}

	/** Blocks may begin at the border of any chunk, and cells of a coarse tile do not end where they do. */
	@Test
	void coarseTilesAreClosedWhereverSomethingElseMayBegin() {
		var random = new Random(9);
		for (int round = 0; round < 8; round++) {
			// The last ones only end where a finer tile may begin
			int level = round < 5 ? round : round - 2;
			int chunk = round < 5 ? TileMesher.inSections(level) : SIDE / 2;
			var tile = Cells.columns(random, SIDE, HEIGHT);
			var mesher = new TileMesher(true, 0);
			mesher.mesh(LOOKS, tile, level, new Columns[4], chunk);
			var solid = spots(mesher.solid, 1 << level);
			int hidden = 0;
			for (int i = 0; i < 4 * SIDE * SIDE; i++) {
				int side = 2 + i / (SIDE * SIDE);
				int x = i % SIDE;
				int z = i / SIDE % SIDE;
				int nextX = x + STEPS[side][0];
				int nextZ = z + STEPS[side][2];
				boolean isInside = Math.min(nextX, nextZ) >= 0 && Math.max(nextX, nextZ) < SIDE;
				if (!isInside || x / chunk == nextX / chunk && z / chunk == nextZ / chunk) {
					continue;
				}
				int lowest = HEIGHT;
				for (int place = 0; place < chunk; place++) {
					int alongX = side < 4 ? x / chunk * chunk + place - x : 0;
					int alongZ = side < 4 ? 0 : z / chunk * chunk + place - z;
					lowest = Math.min(lowest, Math.min(lowestOpening(tile, x + alongX, z + alongZ),
							lowestOpening(tile, nextX + alongX, nextZ + alongZ)));
				}
				for (int y = lowest; y < HEIGHT; y++) {
					var spot = new Spot(side, x, y, z);
					boolean isDrawn = solid.containsKey(spot);
					hidden += isDrawn && isHidden(tile, spot) ? 1 : 0;
					assertEquals(isSolid(tile, x, y, z) && (level > 0 || !isHidden(tile, spot)), isDrawn, spot::toString);
				}
			}
			assertEquals(level > 0, hidden > 0);
		}
	}

	private static int lowestOpening(Columns tile, int x, int z) {
		int y = 0;
		while (isSolid(tile, x, y, z)) {
			y++;
		}
		return y;
	}

	/** What can only be seen through a crack looks like the block on top, so all of it is one face. */
	@Test
	void whatClosesCracksHasOneLook() {
		int hole = 11;
		var lower = layered(10, hole, 6);
		var mesher = new TileMesher(true, 0);
		mesher.mesh(PLAIN, layered(10, hole, 10), 0, new Columns[] {lower, lower, lower, lower}, TileMesher.UNLIMITED);
		var solid = spots(mesher.solid, 1);
		int[] looks = {1, 1, 1, 2, 2, 3};
		for (int place : new int[] {5, hole}) {
			assertNull(solid.get(new Spot(FarFaces.SOUTH, place, 3, SIDE - 1)));
			for (int y = 4; y < 10; y++) {
				var look = solid.get(new Spot(FarFaces.SOUTH, place, y, SIDE - 1));
				assertEquals(place == hole ? looks[y - 4] : 3, look.color, place + " at " + y);
			}
		}
		// Left and right of the hole and what is seen in there: grass, dirt and two pieces of stone
		assertEquals(2 + 4, PlainFace.of(mesher.solid).stream().filter(face -> face.side() == FarFaces.SOUTH).count());
	}

	/** @return stone, two cells of dirt and one of grass, with one column of another height */
	private static Columns layered(int height, int hole, int heightThere) {
		var to = new Columns.Writer(SIDE);
		for (int column = 0; column < SIDE * SIDE; column++) {
			int top = column == hole ? heightThere : height;
			to.add(Run.of(top - 1, top, 3, 0, 0xF0, 0, false));
			to.add(Run.of(top - 3, top - 1, 2, 0, 0xF0, 0, false));
			to.add(Run.of(0, top - 3, 1, 0, 0xF0, 0, false));
			to.endColumn(0);
		}
		return to.finish();
	}

	/** The numbers of two looks may follow each other like two places in a row do. */
	@Test
	void noFaceGoesOnInTheNextTile() {
		int side = TileKey.SIDE;
		var to = new Columns.Writer(side);
		for (int column = 0; column < side * side; column++) {
			// The look of the last place in the second row is known first, so the one of its first place gets the next number
			int look = column < side || column % side == side - 1 ? 1 : 2;
			to.add(Run.of(0, 2, look, 0, 0xF0, 0, false));
			to.endColumn(0);
		}
		var mesher = new TileMesher(true, 0);
		mesher.mesh(PLAIN, to.finish(), 1, new Columns[4], TileMesher.UNLIMITED);
		for (var face : PlainFace.of(mesher.solid)) {
			int[][] extent = extent(face);
			assertTrue(extent[0][1] <= 2 * side && extent[2][1] <= 2 * side, face.toString());
		}
		assertEquals(side * side, spots(mesher.solid, 2).keySet().stream().filter(spot -> spot.side == FarFaces.UP).count());
	}
}
