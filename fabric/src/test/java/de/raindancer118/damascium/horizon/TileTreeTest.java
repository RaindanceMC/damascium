package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.TileTree.State;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The theorem is in docs/proof/horizon.md, 3. */
class TileTreeTest {
	private static final double REACH = 6000;
	private static final double CELL = 300;

	private final Random random = new Random(7);
	private final Map<Long, State> states = new HashMap<>();

	@Test
	void everyPlaceIsDrawnOnceAndFineEnough() {
		var tree = new TileTree(tile -> State.READY);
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
			states.clear();
			double missing = random.nextDouble();
			var tree = new TileTree(tile -> states.computeIfAbsent(tile, any -> randomState(missing)));
			double x = random.nextDouble(-1E5, 1E5);
			double z = random.nextDouble(-1E5, 1E5);
			tree.select(x, z, REACH, CELL);
			for (long tile : tree.drawn) {
				assertEquals(State.READY, states.get(tile));
			}
			for (long tile : tree.wanted) {
				assertEquals(State.MISSING, states.get(tile));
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
		return what < missing ? State.MISSING : what < missing + 0.02 ? State.NOTHING : State.READY;
	}

	/** Where nothing is drawn, either there is nothing or it is still wanted and nothing coarser could stand in for it. */
	private void checkPlace(TileTree tree, double x, double z, double placeX, double placeZ) {
		int owners = owners(tree, placeX, placeZ);
		assertTrue(owners <= 1);
		int level = TileTree.coarsest(REACH, CELL);
		boolean hasSubstitute = false;
		while (true) {
			long tile = tileAt(level, placeX, placeZ);
			var state = states.get(tile);
			if (state == State.NOTHING) {
				return;
			}
			if (level == 0 || TileKey.distance(tile, x, z) >= CELL * (1 << level)) {
				if (state == State.MISSING) {
					assertTrue(tree.wanted.contains(tile));
				}
				// Four finer ones may stand in for a missing one, and one of them may know that there is nothing
				boolean isNothingThere = level > 0 && states.get(tileAt(level - 1, placeX, placeZ)) == State.NOTHING;
				if (owners == 0 && !isNothingThere) {
					assertFalse(state == State.READY || hasSubstitute);
				}
				return;
			}
			hasSubstitute |= state == State.READY;
			level--;
		}
	}

	@Test
	void theFinerOnesStayUntilTheCoarseOneIsThere() {
		long coarse = TileKey.at(1, 1000, 0);
		var tree = new TileTree(tile -> tile == coarse ? State.MISSING : State.READY);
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
			owners += tileAt(TileKey.level(tile), x, z) == tile ? 1 : 0;
		}
		return owners;
	}

	private static long tileAt(int level, double x, double z) {
		return TileKey.at(level, (int) Math.floor(x), (int) Math.floor(z));
	}
}
