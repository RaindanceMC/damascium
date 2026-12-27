package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.TileTree.State;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The theorem is in docs/proof/horizon.md, 3. */
class TileTreeTest {
	private static final double REACH = 6000;
	private static final double CELL = 300;

	private final Random random = new Random(7);
	private final Map<Long, State> states = new HashMap<>();
	private boolean isInParts = true;

	private TileTree treeOf(ToStates tiles) {
		return new TileTree(new TileTree.Tiles() {
			@Override
			public State state(long tile) {
				return tiles.state(tile);
			}

			@Override
			public boolean isInParts(long tile) {
				return isInParts;
			}
		});
	}

	private interface ToStates {
		State state(long tile);
	}

	@Test
	void everyPlaceIsDrawnOnceAndFineEnough() {
		var tree = treeOf(tile -> State.READY);
		for (int round = 0; round < 20; round++) {
			double x = random.nextDouble(-1E5, 1E5);
			double z = random.nextDouble(-1E5, 1E5);
			tree.select(x, z, REACH, CELL);
			assertTrue(tree.wanted.isEmpty());
			for (long tile : tree.drawn) {
				int level = TileKey.level(tile);
				double distance = TileKey.distance(tile, x, z);
				assertTrue(level == 0 || distance >= CELL * (1 << level));
				boolean isCoarsest = level == TileTree.coarsest(REACH, CELL);
				assertTrue(isCoarsest || TileKey.distance(TileKey.parent(tile), x, z) < CELL * (2 << level), "needlessly fine");
			}
			for (int i = 0; i < 1000; i++) {
				double angle = random.nextDouble(2 * Math.PI);
				double distance = random.nextDouble(REACH);
				assertEquals(1, owners(tree, x + distance * Math.cos(angle), z + distance * Math.sin(angle)));
			}
		}
	}

	@Test
	void nothingIsDrawnTwiceHoweverMuchIsMissing() {
		for (int round = 0; round < 60; round++) {
			isInParts = round % 3 > 0;
			states.clear();
			double missing = random.nextDouble();
			var tree = treeOf(tile -> states.computeIfAbsent(tile, any -> randomState(missing)));
			double x = random.nextDouble(-1E5, 1E5);
			double z = random.nextDouble(-1E5, 1E5);
			tree.select(x, z, REACH, CELL);
			for (long tile : tree.drawn) {
				assertEquals(State.READY, states.get(tile));
			}
			for (long tile : tree.wanted) {
				assertEquals(State.MISSING, states.get(tile));
			}
			for (long tile : tree.empty) {
				assertEquals(State.NOTHING, states.get(tile));
			}
			for (int i = 0; i < 500; i++) {
				double angle = random.nextDouble(2 * Math.PI);
				double distance = random.nextDouble(REACH);
				checkPlace(tree, x, z, x + distance * Math.cos(angle), z + distance * Math.sin(angle));
			}
		}
	}

	private State randomState(double missing) {
		double what = random.nextDouble();
		return what < missing ? State.MISSING : what < missing + 0.02 ? State.NOTHING : what < missing + 0.03 ? State.HIDDEN : State.READY;
	}

	/** Where nothing is drawn, either there is nothing or it is still wanted and nothing coarser could stand in for it. */
	private void checkPlace(TileTree tree, double x, double z, double placeX, double placeZ) {
		int owners = owners(tree, placeX, placeZ);
		assertTrue(owners <= 1);
		int level = TileTree.root(REACH, CELL);
		boolean hasSubstitute = false;
		while (true) {
			long tile = tileAt(level, placeX, placeZ);
			double distance = TileKey.distance(tile, x, z);
			// Those that are only there to stand in do not know more than the finer ones
			boolean onlyStandsIn = distance < CELL * (1 << level) / 2 && level > 1;
			var state = states.get(tile);
			if (state == State.HIDDEN || state == State.NOTHING && !onlyStandsIn) {
				return;
			}
			if (level == 0 || distance >= CELL * (1 << level)) {
				if (state == State.MISSING) {
					assertTrue(tree.wanted.contains(tile));
				}
				// Four finer ones may stand in for a missing one, and one of them may know that there is nothing
				var finer = level > 0 ? states.get(tileAt(level - 1, placeX, placeZ)) : null;
				if (owners == 0 && finer != State.NOTHING && finer != State.HIDDEN) {
					assertFalse(state == State.READY || hasSubstitute);
				}
				return;
			}
			hasSubstitute |= state == State.READY;
			level--;
		}
	}

	@Test
	void fewCoarseTilesCoverEverythingAtFirst() {
		var tree = treeOf(tile -> states.getOrDefault(tile, State.MISSING));
		tree.select(0, 0, REACH, CELL);
		assertTrue(tree.standIns.size() * 8 < tree.wanted.size(), tree.standIns.size() + " for " + tree.wanted.size());
		tree.standIns.forEach(tile -> states.put(tile, State.READY));
		tree.select(0, 0, REACH, CELL);
		assertTrue(tree.standIns.isEmpty());
		for (int i = 0; i < 1000; i++) {
			double angle = random.nextDouble(2 * Math.PI);
			double distance = random.nextDouble(REACH);
			assertEquals(1, owners(tree, distance * Math.cos(angle), distance * Math.sin(angle)));
		}
	}

	@Test
	void nothingGetsCoarserAgain() {
		var tree = treeOf(tile -> states.getOrDefault(tile, State.MISSING));
		tree.select(0, 0, REACH, CELL);
		var wanted = tree.wanted.toLongArray();
		tree.standIns.forEach(tile -> states.put(tile, State.READY));
		int last = wanted.length - 1;
		for (int i = 0; i < last; i++) {
			states.put(wanted[i], State.READY);
		}
		tree.select(0, 0, REACH, CELL);
		assertEquals(1, tree.wanted.size());
		int size = TileKey.blocks(TileKey.level(wanted[last]));
		assertEquals(1, owners(tree, (TileKey.x(wanted[last]) + 0.5) * size, (TileKey.z(wanted[last]) + 0.5) * size));

		states.put(wanted[last], State.READY);
		tree.select(0, 0, REACH, CELL);
		assertEquals(wanted.length, tree.drawn.size());

		// Something new comes into reach
		states.put(wanted[last], State.MISSING);
		tree.select(0, 0, REACH, CELL);
		assertEquals(wanted.length, tree.drawn.size());
		assertTrue(tree.drawn.containsAll(LongList.of(wanted).subList(0, last)), "the others stay");
		assertTrue(tree.standIns.isEmpty());
	}

	/** What finer tiles are there for is never coarse, however much is missing beside them. */
	@Test
	void whatIsThereIsDrawn() {
		int fine = 0;
		for (int round = 0; round < 30; round++) {
			states.clear();
			double missing = random.nextDouble();
			var tree = treeOf(tile -> states.computeIfAbsent(tile, any -> random.nextDouble() < missing ? State.MISSING : State.READY));
			tree.select(0, 0, REACH, CELL);
			for (int i = 0; i < 2000; i++) {
				double angle = random.nextDouble(2 * Math.PI);
				double distance = random.nextDouble(REACH);
				double x = distance * Math.cos(angle);
				double z = distance * Math.sin(angle);
				int level = TileTree.root(REACH, CELL);
				while (level > 0 && TileKey.distance(tileAt(level, x, z), 0, 0) < CELL * (1 << level)) {
					level--;
				}
				long best = tileAt(level, x, z);
				// Something even coarser that is still there from before leaves out larger parts
				boolean isAnyCoarser = IntStream.rangeClosed(level + 3, TileTree.root(REACH, CELL))
						.anyMatch(coarser -> states.get(tileAt(coarser, x, z)) == State.READY);
				boolean hasUsualStandIn = states.get(tileAt(level + 2, x, z)) != State.MISSING;
				if (states.get(best) == State.READY && hasUsualStandIn && !isAnyCoarser) {
					fine++;
					// Four that are missing one of them may still be a single one
					boolean isDrawn = tree.drawn.contains(best) || tree.drawn.contains(TileKey.parent(best));
					assertTrue(isDrawn && owners(tree, x, z) == 1, "level " + level);
				}
			}
		}
		assertTrue(fine > 1000, fine + " places");
	}

	/** Whoever climbs high enough needs the tiles below as well, but sees the blocks until they are there. */
	@Test
	void nothingCoarseStandsInForBlocksThatAreThere() {
		double near = 200;
		var tree = treeOf(tile -> {
			int size = TileKey.blocks(TileKey.level(tile));
			boolean isNear = Math.hypot(farther(TileKey.x(tile), size), farther(TileKey.z(tile), size)) < near;
			return isNear ? State.SHOWN : State.READY;
		});
		tree.select(0, 0, REACH, CELL);
		assertTrue(tree.isCovered());
		assertTrue(tree.standIns.isEmpty());
		assertFalse(tree.wanted.isEmpty());
		tree.drawn.forEach(tile -> assertTrue(TileKey.level(tile) == 0 || TileKey.distance(tile, 0, 0) >= CELL, "coarse"));
	}

	/** The first tile beyond the blocks is still on its way. */
	@Test
	void nothingCoarseLiesOnBlocksIfSomethingBesideThemIsMissing() {
		double near = 200;
		var tree = treeOf(tile -> {
			int size = TileKey.blocks(TileKey.level(tile));
			boolean isNear = Math.hypot(farther(TileKey.x(tile), size), farther(TileKey.z(tile), size)) < near;
			return isNear ? State.SHOWN : TileKey.level(tile) < 2 ? State.MISSING : State.READY;
		});
		tree.select(0, 0, REACH, CELL);
		assertTrue(tree.isCovered());
		assertEquals(0, owners(tree, 30, 30));
		assertEquals(0, owners(tree, 120, -120));
		assertEquals(1, owners(tree, 200, 200));
		isInParts = false;
		tree.select(0, 0, REACH, CELL);
		assertEquals(1, owners(tree, 30, 30), "better coarse than a hole beside the blocks");
	}

	@Test
	void partsAreThoseOfTilesTwoLevelsFiner() {
		long tile = TileKey.of(5, -3, 2);
		for (int child = 0; child < 4; child++) {
			long finer = TileKey.child(tile, child);
			assertEquals(Parts.ALL, Parts.ofParent(0, Parts.ALL) | Parts.ofParent(1, Parts.ALL) | Parts.ofParent(2, Parts.ALL)
					| Parts.ofParent(3, Parts.ALL));
			assertEquals(4, Integer.bitCount(Parts.ofParent(child, Parts.ALL)));
			assertTrue((Parts.ofParent(child, Parts.ALL) >> Parts.of(tile, finer) & 1) != 0);
			for (int i = 0; i < 4; i++) {
				long finest = TileKey.child(finer, i);
				assertEquals(1 << Parts.of(tile, finest),
						Parts.ofParent(child, Parts.ofParent(i, Parts.ALL) | 1 << Parts.of(finer, finest)));
				assertEquals(Parts.of(tile, finest), Parts.of(tile, TileKey.child(TileKey.child(finest, 3), 3)));
				assertEquals(0, Parts.ofParent(child, Parts.ofParent(i, Parts.ALL) & ~(1 << Parts.of(finer, finest))));
			}
		}
	}

	private static double farther(int place, int size) {
		return Math.max(Math.abs((double) place * size), Math.abs((place + 1.0) * size));
	}

	@Test
	void theFinerOnesStayUntilTheCoarseOneIsThere() {
		long coarse = TileKey.at(1, 1000, 0);
		var tree = treeOf(tile -> tile == coarse ? State.MISSING : State.READY);
		tree.select(0, 0, REACH, CELL);
		assertEquals(1, tree.wanted.size());
		assertEquals(coarse, tree.wanted.getLong(0));
		for (int i = 0; i < 4; i++) {
			assertTrue(tree.drawn.contains(TileKey.child(coarse, i)));
		}
	}

	private static int owners(TileTree tree, double x, double z) {
		int owners = 0;
		for (long tile : tree.drawn) {
			boolean isThere = tileAt(TileKey.level(tile), x, z) == tile;
			owners += isThere && (tree.finer(tile) >> Parts.of(tile, tileAt(0, x, z)) & 1) == 0 ? 1 : 0;
		}
		return owners;
	}

	private static long tileAt(int level, double x, double z) {
		return TileKey.at(level, (int) Math.floor(x), (int) Math.floor(z));
	}
}
