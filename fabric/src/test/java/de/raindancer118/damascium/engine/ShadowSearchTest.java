package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.ShadowSearch.Found;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Lemma 38 of docs/PROOF.md. */
class ShadowSearchTest {
	private static final int DOWN = 0;
	private static final int UP = 1;
	private static final int WEST = 4;
	private static final int EAST = 5;
	private static final int[] MIDDLE = {100, 5, -50};
	private static final float ENDLESS = 1E9F;
	private static final Reach.InView IN_VIEW = (x, z) -> Math.abs(x - 100) <= 6 && Math.abs(z + 50) <= 6;
	private static final Vector3f NOON = new Vector3f(0, 1, 0);
	private static final long SHAFT = 1L << UP * 6 + DOWN | 1L << DOWN * 6 + UP;

	private final Random random = new Random(118);
	private int onMap;
	private int whole;
	private int left;

	@BeforeEach
	void start() {
		onMap = 0;
		whole = 0;
		left = 0;
	}

	private static ShadowLight light(Vector3f towards) {
		return new ShadowLight(towards, ENDLESS, ENDLESS, 0);
	}

	private static long[] everything(Grid grid) {
		var all = new long[(grid.slots() + 63) / 64];
		Arrays.fill(all, -1);
		return all;
	}

	private static long[] only(Grid grid, int... slots) {
		var seen = new long[(grid.slots() + 63) / 64];
		for (int slot : slots) {
			seen[slot >> 6] |= 1L << slot;
		}
		return seen;
	}

	private static Found find(Grid grid, ShadowLight light, long[] seen) {
		return new ShadowSearch(grid).find(100, 5, -50, light, seen, IN_VIEW);
	}

	/** @return whether something in there would be on the map */
	private static boolean has(Grid grid, ShadowLight light, long[] seen, int slot) {
		byte before = grid.content[slot];
		grid.content[slot] |= Grid.HAS_OPAQUE;
		boolean has = find(grid, light, seen).has(slot);
		grid.content[slot] = before;
		return has;
	}

	private static boolean has(Grid grid, Vector3f towards, int slot) {
		return has(grid, light(towards), everything(grid), slot);
	}

	private static Grid open() {
		return ReachTest.grid(Grid.READY, Grid.OPEN);
	}

	/** Roofs everything in at this height. */
	private static Grid roofed(int y) {
		var grid = open();
		for (int x = 94; x <= 106; x++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(x, y, z)] = 0;
			}
		}
		return grid;
	}

	private Grid landscape() {
		var grid = open();
		int ground = grid.bottom + 4 + random.nextInt(grid.height - 4);
		for (int slot = 0; slot < grid.slots(); slot++) {
			boolean isAir = grid.y(slot) >= ground + random.nextInt(3);
			int kind = random.nextInt(6);
			grid.sight[slot] = isAir ? Grid.OPEN : kind < 2 ? 0 : ReachTest.sight(random, 1 + random.nextInt(6));
			// Inside of the ground nothing has a face
			grid.content[slot] = isAir && random.nextInt(20) != 0 || !isAir && kind == 0 ? 0 : Grid.HAS_OPAQUE;
			grid.state[slot] = random.nextInt(60) == 0 ? Grid.UNKNOWN : random.nextInt(60) == 0 ? Grid.WAITING : Grid.READY;
		}
		return grid;
	}

	private Vector3f someLight() {
		return new Vector3f(random.nextFloat() - 0.5F, random.nextInt(4) == 0 ? random.nextFloat() * 0.1F : random.nextFloat(),
				random.nextFloat() - 0.5F).normalize();
	}

	/**
	 * Goes from a place in sight up to the light, in all directions that it may have until the next search, and from wherever the camera
	 * may be then.
	 */
	@Test
	void everyRayMeetsTheSameFace() {
		for (int world = 0; world < 600; world++) {
			var grid = landscape();
			var light = new ShadowLight(someLight(), world % 3 == 0 ? ENDLESS : 10 + random.nextInt(110),
					world % 5 < 2 ? ENDLESS : 20 + random.nextInt(100), 0);
			int[] visible = random.ints(1 + random.nextInt(40), 0, grid.slots()).filter(slot -> IN_VIEW.test(grid.x(slot), grid.z(slot)))
					.toArray();
			if (visible.length == 0) {
				continue;
			}
			var found = new ShadowSearch(grid, world % 4 == 0 ? 2 : 12).find(100, 5, -50, light, only(grid, visible), IN_VIEW);
			for (int i = 0; i < 1000; i++) {
				follow(grid, light, found, visible[random.nextInt(visible.length)]);
			}
			for (int slot = 0; slot < grid.slots(); slot++) {
				left += grid.content[slot] != 0 && IN_VIEW.test(grid.x(slot), grid.z(slot)) && !found.has(slot) ? 1 : 0;
			}
		}
		assertTrue(onMap > 400_000, "only " + onMap);
		assertTrue(whole > 50_000, "only " + whole);
		assertTrue(left > 200_000, "only " + left);
	}

	private record Step(int[] at, int enters, int leaves, double way) {}

	private void follow(Grid grid, ShadowLight light, Found found, int visible) {
		var camera = new double[3];
		boolean isNextDoor = false;
		for (int axis = 0; axis < 3; axis++) {
			camera[axis] = 16 * (MIDDLE[axis] - 1) + 0.5 + random.nextDouble() * 47;
			isNextDoor |= Math.floor(camera[axis] / 16) != MIDDLE[axis];
		}
		float reach = light.reach() + (isNextDoor ? 16 : 0);
		// A pack also reads a bit to the side
		double[] from = {16 * grid.x(visible), 16 * grid.y(visible), 16 * grid.z(visible)};
		var way = turned(light.towards());
		for (int axis = 0; axis < 3; axis++) {
			from[axis] += random.nextDouble() * 48 - 16;
		}
		double closer = 0;
		for (int axis = 0; axis < 3; axis++) {
			closer += (from[axis] - camera[axis]) * way.get(axis);
		}
		var steps = steps(grid, from, way);
		if (steps == null) {
			return;
		}
		var last = steps.getLast();
		int end = grid.slot(last.at[0], last.at[1], last.at[2]);
		boolean isOutside = last.leaves >= 2;
		boolean comes = true;
		// Through blocks, because the terrain ends there or because what is there is not on the map
		boolean isInside = isOutside && !isAir(grid, end);
		for (int i = steps.size() - 1; i >= 0; i--) {
			var step = steps.get(i);
			int slot = grid.slot(step.at[0], step.at[1], step.at[2]);
			isInside &= !isAir(grid, slot);
			if (!isKept(step.at, camera, reach) || closer + step.way > light.depth()) {
				comes = true;
				isInside = grid.state[slot] != Grid.UNKNOWN;
				continue;
			}
			if (!comes && !isInside) {
				return;
			}
			boolean isWanted = isKept(step.at, camera, light.reach());
			if (isWanted && (grid.content[slot] != 0 || grid.state[slot] == Grid.WAITING)) {
				assertTrue(found.has(slot), () -> "misses " + Arrays.toString(step.at) + " towards " + light);
				onMap++;
				if (isInside) {
					assertTrue(found.isWhole(slot), () -> "not whole " + Arrays.toString(step.at) + " towards " + light);
					whole++;
				}
			}
			comes &= i == 0 || (grid.sight(slot) >>> step.leaves * 6 + step.enters & 1) != 0;
		}
	}

	private static boolean isAir(Grid grid, int slot) {
		return grid.state[slot] == Grid.UNKNOWN
				|| grid.state[slot] == Grid.READY && grid.content[slot] == 0 && grid.sight[slot] == Grid.OPEN;
	}

	/** Like cull.csh. */
	private static boolean isKept(int[] at, double[] camera, float reach) {
		for (int axis = 0; axis < 3; axis++) {
			double begins = 16 * at[axis] - camera[axis];
			if (begins - 1.125 >= reach || begins + 17.125 <= -reach) {
				return false;
			}
		}
		return true;
	}

	/** @return all sections up to where the terrain ends, or null if it does not even begin there */
	private static ArrayList<Step> steps(Grid grid, double[] from, Vector3f way) {
		var steps = new ArrayList<Step>();
		int[] at = new int[3];
		double[] next = new double[3];
		for (int axis = 0; axis < 3; axis++) {
			at[axis] = (int) Math.floor(from[axis] / 16);
			next[axis] = (16 * (at[axis] + (way.get(axis) > 0 ? 1 : 0)) - from[axis]) / way.get(axis);
		}
		int enters = -1;
		while (grid.slot(at[0], at[1], at[2]) >= 0 && IN_VIEW.test(at[0], at[2])) {
			int axis = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
			boolean isUp = way.get(axis) > 0;
			int leaves = (axis == 0 ? 4 : axis == 1 ? 0 : 2) + (isUp ? 1 : 0);
			// What is closest to the light in there
			steps.add(new Step(at.clone(), enters, leaves, next[axis]));
			enters = leaves ^ 1;
			at[axis] += isUp ? 1 : -1;
			next[axis] += 16 / Math.abs(way.get(axis));
		}
		return steps.isEmpty() ? null : steps;
	}

	/** By at most three degrees. */
	private Vector3f turned(Vector3f towards) {
		var axis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).cross(towards).normalize();
		return new Vector3f(towards).rotate(new Quaternionf().rotationAxis((float) Math.toRadians(3) * random.nextFloat(), axis))
				.normalize();
	}

	/** What is found for those far away is never less. */
	@Test
	void theFloodCoversAllWays() {
		int more = 0;
		for (int world = 0; world < 300; world++) {
			var grid = landscape();
			var light = new ShadowLight(someLight(), world % 2 == 0 ? ENDLESS : 60, world % 3 == 0 ? ENDLESS : 60, 0);
			var seen = world % 4 == 0 ? everything(grid) : only(grid, random.ints(30, 0, grid.slots()).toArray());
			var exact = find(grid, light, seen);
			var close = new ShadowSearch(grid, 3).find(100, 5, -50, light, seen, IN_VIEW);
			var far = new ShadowSearch(grid, -1).find(100, 5, -50, light, seen, IN_VIEW);
			for (int slot = 0; slot < grid.slots(); slot++) {
				assertTrue(!exact.has(slot) || close.has(slot));
				assertTrue(!close.has(slot) || far.has(slot));
				assertEquals(exact.isWhole(slot), far.isWhole(slot));
				more += far.has(slot) && !close.has(slot) ? 1 : 0;
			}
		}
		assertTrue(more > 300, "only " + more);
	}

	@Test
	void lightDoesNotGetUnderARoof() {
		var grid = roofed(8);
		assertTrue(has(grid, NOON, grid.slot(100, 9, -50)));
		assertTrue(has(grid, NOON, grid.slot(100, 8, -50)), "what is on top of it");
		assertFalse(has(grid, NOON, grid.slot(100, 7, -50)));
	}

	/** Through a hole it only gets as far to the side as it leans. */
	@Test
	void lightGoesStraightOnBehindAHole() {
		var grid = roofed(8);
		grid.sight[grid.slot(100, 8, -50)] = SHAFT;
		assertTrue(has(grid, NOON, grid.slot(100, 7, -50)));
		assertTrue(has(grid, NOON, grid.slot(100, -4, -50)));
		assertFalse(has(grid, NOON, grid.slot(103, 5, -50)));
		var afternoon = new Vector3f(0.5F, 1, 0).normalize();
		assertTrue(has(grid, afternoon, grid.slot(98, 5, -50)));
		assertFalse(has(grid, afternoon, grid.slot(102, 5, -50)));
		assertFalse(has(grid, afternoon, grid.slot(100, 3, -50)));
	}

	@Test
	void itNeverComesFromBelow() {
		var grid = roofed(8);
		int around = grid.slot(100, 6, -50);
		grid.sight[grid.slot(101, 8, -50)] = SHAFT;
		grid.sight[grid.slot(101, 7, -50)] = SHAFT;
		grid.sight[grid.slot(101, 6, -50)] = 1L << UP * 6 + WEST | 1L << WEST * 6 + UP;
		assertFalse(has(grid, new Vector3f(-0.3F, 1, 0).normalize(), around));
		assertTrue(has(grid, new Vector3f(0.7F, 1, 0).normalize(), around));
	}

	/** Behind a hill it stays bright, but nobody can tell what is on the map there. */
	@Test
	void whatShadesNothingInSightIsLeftOut() {
		var grid = open();
		var noon = light(NOON);
		var seen = only(grid, grid.slot(100, 5, -50));
		assertTrue(has(grid, noon, seen, grid.slot(100, 5, -50)));
		assertTrue(has(grid, noon, seen, grid.slot(100, 8, -50)));
		assertTrue(has(grid, noon, seen, grid.slot(101, 7, -51)), "smooth edges");
		assertFalse(has(grid, noon, seen, grid.slot(100, 3, -50)));
		assertFalse(has(grid, noon, seen, grid.slot(104, 7, -50)));
		var afternoon = light(new Vector3f(1, 1, 0).normalize());
		assertTrue(has(grid, afternoon, seen, grid.slot(104, 9, -50)));
	}

	/** Beyond the end there are the mountains of Distant Horizons. */
	@Test
	void shadowsMayFallOutOfTheTerrain() {
		var grid = open();
		var light = light(new Vector3f(1, 1, 0).normalize());
		assertTrue(has(grid, light, only(grid), grid.slot(94, 5, -50)));
		assertTrue(has(grid, light, only(grid), grid.slot(97, 8, -50)));
		Arrays.fill(grid.sight, 0);
		assertFalse(has(grid, light, only(grid), grid.slot(94, 5, -50)));
	}

	/** Deep down the map does not reach up to the grass, and begins with the ceiling. */
	@Test
	void theCeilingOfADeepCaveIsOnTheMap() {
		var grid = open();
		for (int slot = 0; slot < grid.slots(); slot++) {
			grid.sight[slot] = grid.y(slot) > 9 ? Grid.OPEN : 0;
			grid.content[slot] = grid.y(slot) > 9 ? 0 : Grid.HAS_OPAQUE;
		}
		int cave = grid.slot(100, 5, -50);
		assertFalse(find(grid, light(NOON), only(grid, cave)).has(cave));
		for (var light : new ShadowLight[] {new ShadowLight(NOON, ENDLESS, 60, 0), new ShadowLight(NOON, 40, ENDLESS, 0)}) {
			var found = find(grid, light, only(grid, cave));
			assertTrue(found.isWhole(cave));
			assertTrue(found.isWhole(grid.slot(100, 6, -50)));
		}
		// The grass is on it as long as it is close enough
		var enough = find(grid, new ShadowLight(NOON, ENDLESS, 150, 0), only(grid, cave));
		assertFalse(enough.has(cave));
		assertTrue(enough.has(grid.slot(100, 9, -50)));
		assertFalse(enough.isWhole(grid.slot(100, 9, -50)));
	}

	@Test
	void facesThatLeanOutCountForTheirNeighbours() {
		var grid = roofed(8);
		int below = grid.slot(100, 7, -50);
		grid.content[below] = Grid.HAS_OPAQUE | Grid.LEANS_OUT;
		assertTrue(find(grid, light(NOON), everything(grid)).has(below));
		int deeper = grid.slot(100, 6, -50);
		grid.content[deeper] = Grid.HAS_OPAQUE | Grid.LEANS_OUT;
		assertFalse(find(grid, light(NOON), everything(grid)).has(deeper));
	}

	@Test
	void onlyWhatHasFacesIsWorthIt() {
		var grid = open();
		int slot = grid.slot(100, 5, -50);
		assertFalse(find(grid, light(NOON), everything(grid)).has(slot));
		grid.state[slot] = Grid.WAITING;
		assertTrue(find(grid, light(NOON), everything(grid)).has(slot));
	}

	@Test
	void whatIsTooFarAwayIsLeftOut() {
		var grid = open();
		Arrays.fill(grid.content, Grid.HAS_OPAQUE);
		// It begins less than 15 blocks away, and the camera may be next door: two sections along each axis
		var found = find(grid, new ShadowLight(NOON, 14, ENDLESS, 0), everything(grid));
		assertEquals(5 * 5 * 5, Arrays.stream(found.all()).map(Long::bitCount).sum());
	}

	/** Sun and moon are across from each other, and at the horizon one takes over from the other. */
	@Test
	void theOtherOneIsReadyBeforeItRises() {
		var grid = landscape();
		var dusk = light(new Vector3f(-1, 0.05F, 0).normalize());
		var moonrise = light(new Vector3f(1, 0, 0));
		assertTrue(dusk.holdsFor(moonrise));
		assertFalse(light(new Vector3f(-1, 0.5F, 0).normalize()).holdsFor(light(new Vector3f(1, -0.5F, 0).normalize())));
		for (int i = 0; i < 100; i++) {
			var seen = only(grid, random.ints(30, 0, grid.slots()).toArray());
			var before = find(grid, dusk, seen);
			var after = find(grid, light(new Vector3f(1, 0.1F, 0).normalize()), seen);
			for (int slot = 0; slot < grid.slots(); slot++) {
				assertEquals(before.has(slot), after.has(slot) || before.has(slot));
			}
		}
	}

	@Test
	void itIsLookedForAgainBeforeItIsWrong() {
		var light = light(NOON);
		assertFalse(light.isOld(light(new Vector3f((float) Math.sin(0.03), (float) Math.cos(0.03), 0))));
		var later = light(new Vector3f((float) Math.sin(0.045), (float) Math.cos(0.045), 0));
		assertTrue(light.isOld(later));
		assertTrue(light.holdsFor(later));
		assertFalse(light.holdsFor(light(new Vector3f((float) Math.sin(0.055), (float) Math.cos(0.055), 0))));
		assertTrue(light.isOld(new ShadowLight(NOON, 5, ENDLESS, 0)));
		assertTrue(light.isOld(new ShadowLight(NOON, ENDLESS, 5, 0)));
		assertTrue(light.isOld(new ShadowLight(NOON, ENDLESS, ENDLESS, 5)));
		assertTrue(light.isOld(null));
	}
}
