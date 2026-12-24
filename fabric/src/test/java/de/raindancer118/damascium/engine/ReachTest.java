package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.function.IntPredicate;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ReachTest {
	private static final int UP = 1;
	private static final int DOWN = 0;
	private static final int WEST = 4;
	private static final int EAST = 5;

	static Grid grid(byte state, long sight) {
		var grid = new Grid(6, -4, 24);
		grid.center(100, -50, (first, x, z) -> {
		});
		Arrays.fill(grid.state, state);
		Arrays.fill(grid.sight, sight);
		return grid;
	}

	static Reachable find(Grid grid) {
		return new Reach(grid).find(100, 5, -50, true, false, null, (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6);
	}

	@Test
	void openAirReachesEverythingInView() {
		assertEquals(13 * 13 * 24, find(grid(Grid.READY, Grid.OPEN)).all().length);
	}

	@Test
	void wallsStopTheSearch() {
		var grid = grid(Grid.READY, Grid.OPEN);
		for (int x = 94; x <= 106; x++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(x, 1, z)] = 0;
			}
		}
		var result = find(grid);
		assertTrue(result.contains(grid.slot(100, 1, -50)));
		assertFalse(result.contains(grid.slot(100, 0, -50)));
		assertFalse(result.contains(grid.slot(105, -4, -45)));
	}

	/** Flowers do not always stay in their block. */
	@Test
	void facesThatLeanOutAreFoundFromNextDoor() {
		var grid = grid(Grid.READY, Grid.OPEN);
		for (int x = 94; x <= 106; x++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(x, 1, z)] = 0;
			}
		}
		int below = grid.slot(103, 0, -50);
		int farBelow = grid.slot(103, -1, -50);
		assertFalse(find(grid).contains(below));
		grid.content[below] = Grid.HAS_OPAQUE | Grid.LEANS_OUT;
		grid.content[farBelow] = Grid.HAS_OPAQUE | Grid.LEANS_OUT;
		grid.content[grid.slot(103, -2, -50)] = Grid.HAS_OPAQUE;
		var result = find(grid);
		assertTrue(result.contains(below));
		assertTrue(result.isNear(below));
		assertFalse(result.contains(grid.slot(103, -2, -50)));
		assertFalse(result.contains(grid.slot(100, 0, -50)));
	}

	@Test
	void aShaftOnlyLeadsDown() {
		var grid = grid(Grid.READY, Grid.OPEN);
		for (int x = 94; x <= 106; x++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(x, 1, z)] = 0;
			}
		}
		grid.sight[grid.slot(100, 1, -50)] = 1L << UP * 6 + DOWN;
		var result = find(grid);
		assertTrue(result.contains(grid.slot(100, 0, -50)));
		assertTrue(result.contains(grid.slot(103, -2, -50)));
		// Up again would be a turn back
		grid.sight[grid.slot(103, 0, -50)] = 0;
		assertTrue(find(grid).contains(grid.slot(100, -1, -50)));
	}

	@Test
	void noLineRunsStraightThroughASectionFarOffItsWay() {
		var grid = grid(Grid.READY, 0);
		for (int y = 6; y < 10; y++) {
			grid.sight[grid.slot(100, y, -50)] = 1L << DOWN * 6 + UP;
		}
		grid.sight[grid.slot(100, 9, -50)] = 1L << DOWN * 6 + EAST;
		for (int x = 101; x <= 106; x++) {
			grid.sight[grid.slot(x, 9, -50)] = 1L << WEST * 6 + EAST;
		}
		var result = find(grid);
		// Four up and one to the side: whoever enters from the west leaves through the top
		assertTrue(result.contains(grid.slot(101, 9, -50)));
		assertFalse(result.contains(grid.slot(102, 9, -50)));
		// Two up is close enough, the camera may be in the section above and look up from its floor
		grid.sight[grid.slot(100, 7, -50)] = 1L << DOWN * 6 + EAST;
		for (int x = 101; x <= 106; x++) {
			grid.sight[grid.slot(x, 7, -50)] = 1L << WEST * 6 + EAST;
		}
		assertTrue(find(grid).contains(grid.slot(106, 7, -50)));
	}

	@Test
	void lightMayTurnBackWhereItCameFrom() {
		var grid = grid(Grid.READY, 0);
		grid.sight[grid.slot(102, 6, -50)] = 1L << WEST * 6 + EAST | 1L << EAST * 6 + UP;
		grid.sight[grid.slot(103, 6, -50)] = 1L << WEST * 6 + WEST;
		int above = grid.slot(102, 7, -50);
		assertFalse(find(grid).contains(above));
		assertTrue(new Reach(grid).find(100, 5, -50, true, true, null, (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6)
				.contains(above));
	}

	/** Lemma 3 of docs/PROOF.md, for the section of the search and everywhere the camera may be before the next one is done. */
	@Test
	void everyStraightLineIsFollowed() {
		var random = new Random(118);
		int followed = 0;
		for (int world = 0; world < 300; world++) {
			var grid = grid(Grid.READY, 0);
			for (int slot = 0; slot < grid.slots(); slot++) {
				grid.sight[slot] = sight(random, 1 + random.nextInt(4));
				if (random.nextInt(50) == 0) {
					grid.state[slot] = Grid.UNKNOWN;
				}
			}
			int height = random.nextInt(28) - 6;
			var result = new Reach(grid).find(100, height, -50, true, false, null,
					(x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6);
			var places = new int[grid.slots()];
			for (int i = 0; i < result.all().length; i++) {
				places[result.all()[i]] = i;
			}
			for (int line = 0; line < 2000; line++) {
				followed += follow(grid, result::contains, random, height, 1);
				int[] last = {-1};
				followed += follow(grid, slot -> {
					// Lemma 21: what lies behind comes later
					assertTrue(places[slot] > last[0]);
					last[0] = places[slot];
					return result.isNear(slot);
				}, random, height, 0);
			}
		}
		assertTrue(followed > 2_000_000, "only " + followed + " sections");
	}

	/** The same search in the plainest way: every neighbour gets looked up by its place. The order counts too, sections are drawn in it. */
	private static int[] plain(Grid grid, int cameraX, int cameraY, int cameraZ, boolean cull, boolean around, int room,
			Reach.InView inView) {
		var queue = new ArrayList<Integer>();
		var again = new ArrayDeque<Integer>();
		var entered = new int[grid.slots()];
		var followed = new int[grid.slots()];
		int start = 1 << 6;
		var visit = new Object() {
			void at(int x, int y, int z, int side) {
				int slot = grid.slot(x, y, z);
				if (slot < 0 || side == start && entered[slot] != 0 || entered[slot] == 0 && !inView.test(x, z)) {
					return;
				}
				if (entered[slot] == 0) {
					queue.add(slot);
				} else if ((entered[slot] & (side | start)) != 0) {
					return;
				} else if (entered[slot] == followed[slot]) {
					again.push(slot);
				}
				entered[slot] |= side;
			}
		};
		visit.at(cameraX, cameraY, cameraZ, start);
		for (int i = 0; i < 27 * room; i++) {
			visit.at(cameraX + i % 3 - 1, cameraY + i / 3 % 3 - 1, cameraZ + i / 9 - 1, start);
		}
		int top = grid.bottom + grid.height - 1;
		for (int layer : new int[] {grid.bottom, top}) {
			if (layer == grid.bottom && cameraY - room >= layer || layer == top && !around && cameraY + room <= layer) {
				continue;
			}
			for (int ring = 0; ring <= 2 * grid.distance + 2; ring++) {
				for (int x = -ring; x <= ring; x++) {
					visit.at(cameraX + x, layer, cameraZ + ring - Math.abs(x), start);
					visit.at(cameraX + x, layer, cameraZ - ring + Math.abs(x), start);
				}
			}
		}
		for (int head = 0; head < queue.size() || !again.isEmpty();) {
			int slot = head < queue.size() ? queue.get(head++) : again.pop();
			int[] at = {grid.x(slot), grid.y(slot), grid.z(slot)};
			int[] away = {at[0] - cameraX, at[1] - cameraY, at[2] - cameraZ};
			followed[slot] = entered[slot];
			long sight = grid.state[slot] == Grid.UNKNOWN || !cull && grid.state[slot] == Grid.READY ? Grid.OPEN : grid.sight[slot];
			for (int to = 0; to < 6; to++) {
				int axis = to < 2 ? 1 : to < 4 ? 2 : 0;
				int step = to % 2 * 2 - 1;
				boolean open = (entered[slot] & start) != 0;
				int beside = Math.max(Math.abs(away[(axis + 1) % 3]), Math.abs(away[(axis + 2) % 3]));
				for (int from = 0; from < 6; from++) {
					boolean straight = around || from != to && (from != (to ^ 1) || away[axis] * step >= beside - 2 * room);
					open |= straight && (entered[slot] >> from & 1) != 0 && (sight >>> from * 6 + to & 1) != 0;
				}
				if (open && (around || away[axis] * step >= -room)) {
					int[] next = at.clone();
					next[axis] += step;
					visit.at(next[0], next[1], next[2], 1 << (to ^ 1));
				}
			}
		}
		return queue.stream()
				.sorted(Comparator
						.comparingInt(i -> Math.abs(grid.x(i) - cameraX) + Math.abs(grid.y(i) - cameraY) + Math.abs(grid.z(i) - cameraZ)))
				.mapToInt(i -> i).toArray();
	}

	@Test
	void findsTheSameInTheSameOrderAsThePlainWay() {
		var random = new Random(27);
		int found = 0;
		for (int world = 0; world < 400; world++) {
			var grid = grid(Grid.READY, Grid.OPEN);
			int x = 100 + random.nextInt(40) - 20;
			int z = -50 + random.nextInt(40) - 20;
			grid.center(x, z, (first, columnX, columnZ) -> {
			});
			for (int slot = 0; slot < grid.slots(); slot++) {
				grid.state[slot] = (byte) (random.nextInt(20) == 0 ? Grid.UNKNOWN : random.nextInt(4) == 0 ? Grid.WAITING : Grid.READY);
				grid.sight[slot] = random.nextInt(3) == 0 ? Grid.OPEN : sight(random, 1 + random.nextInt(6));
			}
			int y = grid.bottom + random.nextInt(grid.height + 8) - 4;
			boolean cull = random.nextInt(5) != 0;
			boolean around = random.nextInt(4) == 0;
			Reach.InView inView = (columnX, columnZ) -> Math.abs(columnX - x) + Math.abs(columnZ - z) <= 8;
			int[] expected = plain(grid, x, y, z, cull, around, 1, inView);
			var result = new Reach(grid).find(x, y, z, cull, around, null, inView);
			assertArrayEquals(expected, result.all());
			for (int slot : expected) {
				assertTrue(result.contains(slot));
			}
			if (cull && !around) {
				int[] near = plain(grid, x, y, z, true, false, 0, inView);
				assertArrayEquals(Arrays.stream(near).sorted().toArray(), Arrays.stream(result.near(result.all())).sorted().toArray());
			}
			found += expected.length;
		}
		assertTrue(found > 200_000, "only " + found);
	}

	/** Sides in the same group see each other. */
	static long sight(Random random, int groups) {
		int[] group = random.ints(6, 0, groups).toArray();
		long sight = 0;
		for (int from = 0; from < 6; from++) {
			for (int to = 0; to < 6; to++) {
				sight |= group[from] == group[to] ? 1L << from * 6 + to : 0;
			}
		}
		return sight;
	}

	/** @return how many sections the line went through before it hit a wall */
	private static int follow(Grid grid, IntPredicate found, Random random, int height, int room) {
		int[] at = {100 - room + random.nextInt(2 * room + 1), height - room + random.nextInt(2 * room + 1),
			-50 - room + random.nextInt(2 * room + 1)};
		double[] way = {random.nextGaussian(), random.nextGaussian(), random.nextGaussian()};
		double[] next = new double[3];
		for (int axis = 0; axis < 3; axis++) {
			next[axis] = random.nextDouble() / Math.abs(way[axis]);
		}
		return follow(grid, found, at, way, next);
	}

	/**
	 * @param at the section where the line begins.
	 * @param next how far it is to the next section, for each axis
	 */
	static int follow(Grid grid, IntPredicate found, int[] at, double[] way, double[] next) {
		return follow(grid, found, at, way, next, -1);
	}

	/** @param entered the side that the line comes in through, -1 if it begins inside */
	static int follow(Grid grid, IntPredicate found, int[] at, double[] way, double[] next, int entered) {
		int sections = 0;
		while (Math.abs(at[0] - 100) <= 6 && Math.abs(at[2] + 50) <= 6 && at[1] >= grid.bottom - 8
				&& at[1] < grid.bottom + grid.height + 8) {
			int slot = grid.slot(at[0], at[1], at[2]);
			if (slot >= 0) {
				assertTrue(found.test(slot), () -> "misses " + Arrays.toString(at));
				sections++;
			}
			int axis = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
			// Down, up, north, south, west, east
			int leaves = (axis == 0 ? 4 : axis == 1 ? 0 : 2) + (way[axis] > 0 ? 1 : 0);
			if (slot >= 0 && entered >= 0 && grid.state[slot] != Grid.UNKNOWN && (grid.sight[slot] >>> entered * 6 + leaves & 1) == 0) {
				break;
			}
			at[axis] += way[axis] > 0 ? 1 : -1;
			next[axis] += 1 / Math.abs(way[axis]);
			entered = leaves ^ 1;
		}
		return sections;
	}

	@Test
	void sectionsWithoutMeshAreFoundButNotCrossed() {
		var grid = grid(Grid.WAITING, 0);
		var result = find(grid);
		assertTrue(result.contains(grid.slot(100, 5, -50)));
		assertTrue(result.contains(grid.slot(102, 5, -50)));
		assertFalse(result.contains(grid.slot(103, 5, -50)));
	}

	/** Behind a wall, where the camera sees nothing, but the light does. */
	@Test
	void whatThrowsShadowsIsFoundAsWell() {
		var grid = grid(Grid.READY, Grid.OPEN);
		for (int y = grid.bottom; y < grid.bottom + grid.height; y++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(102, y, z)] = 0;
			}
		}
		for (int x = 103; x <= 106; x++) {
			for (int z = -52; z <= -50; z++) {
				grid.sight[grid.slot(x, 9, z)] = 0;
			}
		}
		int behind = grid.slot(104, 5, -47);
		int below = grid.slot(104, 5, -51);
		int farther = grid.slot(106, 5, -47);
		for (int slot : new int[] {behind, below, farther}) {
			grid.content[slot] = Grid.HAS_OPAQUE;
			assertFalse(find(grid).contains(slot));
		}
		var noon = new Vector3f(0, 1, 0);
		Reach.InView inView = (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6;
		var result = new Reach(grid).find(100, 5, -50, true, false, new ShadowLight(noon, 60, 1E9F, 0), inView);
		assertTrue(result.contains(behind));
		assertFalse(result.contains(farther));
		result = new Reach(grid).find(100, 5, -50, true, false, new ShadowLight(noon, 1E9F, 1E9F, 0), inView);
		assertTrue(result.contains(behind));
		assertTrue(result.throwsShadow(behind));
		assertFalse(result.isNear(behind));
		assertFalse(result.isVisible(behind));
		assertFalse(result.contains(below));
		assertArrayEquals(new int[] {behind, farther}, result.opaque(grid.content));
		assertArrayEquals(find(grid).near(find(grid).all()), result.near(result.all()));
	}

	/** Lemma 40 of docs/PROOF.md: up to a distance the same as if everything was wanted, beyond it the same as if nothing was. */
	@Test
	void closeToTheCameraEverythingIsOnTheMap() {
		var random = new Random(40);
		int close = 0;
		int left = 0;
		for (int world = 0; world < 300; world++) {
			var grid = grid(Grid.READY, Grid.OPEN);
			for (int slot = 0; slot < grid.slots(); slot++) {
				grid.sight[slot] = random.nextInt(3) == 0 ? 0 : sight(random, 1 + random.nextInt(6));
				grid.content[slot] = Grid.HAS_OPAQUE;
			}
			var towards = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat(), random.nextFloat() - 0.5F).normalize();
			Reach.InView inView = (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6;
			var everything = new Reach(grid).find(100, 5, -50, true, true, null, inView);
			var usual = new Reach(grid).find(100, 5, -50, true, false, new ShadowLight(towards, 1E9F, 1E9F, 0), inView);
			float distance = 1 + random.nextInt(60);
			var result = new Reach(grid).find(100, 5, -50, true, false, new ShadowLight(towards, 1E9F, 1E9F, distance), inView);
			for (int slot = 0; slot < grid.slots(); slot++) {
				int away = Math.max(Math.abs(grid.y(slot) - 5), Math.max(Math.abs(grid.x(slot) - 100), Math.abs(grid.z(slot) + 50)));
				// The camera may be anywhere in its section, or next door
				if (16 * (away - 2) < distance && everything.contains(slot)) {
					close++;
					assertTrue(result.throwsShadow(slot) && result.lit().isWhole(slot));
				} else if (16 * (away - 3) > distance) {
					assertEquals(usual.throwsShadow(slot), result.throwsShadow(slot));
					left += everything.contains(slot) && !result.throwsShadow(slot) ? 1 : 0;
				}
				assertEquals(usual.isVisible(slot), result.isVisible(slot));
				assertEquals(usual.isNear(slot), result.isNear(slot));
			}
		}
		assertTrue(close > 20_000 && left > 5_000, close + " close, " + left + " left out");
	}

	@Test
	void drawListsRunNearToFarAndFarToNear() {
		var grid = grid(Grid.READY, Grid.OPEN);
		int near = grid.slot(100, 4, -50);
		int middle = grid.slot(103, 5, -50);
		int far = grid.slot(106, 9, -50);
		for (int slot : new int[] {far, near, middle}) {
			grid.content[slot] = Grid.HAS_OPAQUE | Grid.HAS_TRANSLUCENT;
		}
		var result = find(grid);
		assertArrayEquals(new int[] {near, middle, far}, result.opaque(grid.content));
		assertArrayEquals(new int[] {far, middle, near}, result.translucent(grid.content));
	}

	@Test
	void aCameraThatStaysSeesLess() {
		var grid = grid(Grid.READY, Grid.OPEN);
		// A wall with a window next to the camera's section
		for (int y = grid.bottom; y < grid.bottom + grid.height; y++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(101, y, z)] = y == 6 && z == -50 ? Grid.OPEN : 0;
			}
		}
		int level = grid.slot(103, 5, -50);
		int steep = grid.slot(106, 14, -50);
		grid.content[level] = Grid.HAS_OPAQUE | Grid.HAS_TRANSLUCENT;
		grid.content[steep] = Grid.HAS_OPAQUE | Grid.HAS_TRANSLUCENT;
		var result = find(grid);
		assertTrue(result.contains(level));
		assertFalse(result.isNear(level));
		assertTrue(result.isNear(steep));
		// Those that are always needed first
		assertArrayEquals(new int[] {steep, level}, result.opaque(grid.content));
		assertEquals(1, result.countNear(result.opaque(grid.content)));
		assertArrayEquals(new int[] {steep}, result.near(result.translucent(grid.content)));
	}

	@Test
	void everythingCountsAsNearForPacks() {
		var grid = grid(Grid.READY, Grid.OPEN);
		var result = new Reach(grid).find(100, 5, -50, true, true, null, (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6);
		assertEquals(result.all().length, result.countNear(result.all()));
	}

	@Test
	void holdsAroundItsSectionWithRoomForTheEye() {
		var result = find(grid(Grid.READY, Grid.OPEN));
		assertTrue(result.holdsFor(new Vec3(1600, 80, -800)));
		assertTrue(result.holdsFor(new Vec3(1584.6, 64.6, -768.6)));
		assertFalse(result.holdsFor(new Vec3(1584.4, 80, -800)));
		assertFalse(result.holdsFor(new Vec3(1600, 111.6, -800)));
		assertTrue(result.isIn(1600.1, 80.1, -799.9));
		assertFalse(result.isIn(1599.9, 80.1, -799.9));
	}

	@Test
	void seesTheGroundFromAboveTheWorld() {
		var grid = grid(Grid.READY, Grid.OPEN);
		var result = new Reach(grid).find(100, 60, -50, true, false, null, (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6);
		assertEquals(13 * 13 * 24, result.all().length);
	}

	@Test
	void movingReplacesOnlyTheColumnsThatLeft() {
		var grid = grid(Grid.READY, Grid.OPEN);
		int[] replaced = new int[1];
		grid.center(101, -50, (first, x, z) -> {
			replaced[0]++;
			assertEquals(108, x);
			assertEquals(Grid.UNKNOWN, grid.state[first]);
		});
		assertEquals(grid.width, replaced[0]);
		assertEquals(-1, grid.slot(93, 5, -50));
		assertEquals(101, grid.x(grid.slot(101, 5, -50)));
	}
}
