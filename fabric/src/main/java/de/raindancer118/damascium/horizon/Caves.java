package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.LongArrayList;

/** Fills up caves that nobody can look into from far away. See docs/proof/horizon.md, 1. Not for several threads at once. */
final class Caves {
	/** Blocks without any gap. Less than that may be a floor or a platform, and what is below that can be seen from the side. */
	static final int LEAST_ROOF = 8;
	/** By how much another level may see a cave differently, in cells. */
	private static final int SPARE = 2;

	/** What Minecraft tells every player whose world is not flat. */
	private static final int HEIGHT_OF_SEA = 63;

	/** How many blocks there are between the floor of the world and the sea, 0 if no cave is filled up. */
	private final int sea;
	/** What is left of a column. */
	private final LongArrayList runs = new LongArrayList();

	Caves(int sea) {
		this.sea = sea;
	}

	/**
	 * The game of a player and the server have to come to the same number.
	 *
	 * @return what the constructor needs. Without a sky it is dark everywhere, also where players walk around
	 */
	static int sea(boolean hasSky, boolean isFlat, int floor) {
		return hasSky && !isFlat ? HEIGHT_OF_SEA - floor : 0;
	}

	/** @return the same tile without them */
	Columns close(Columns tile, int level) {
		var to = new Columns.Writer(tile.side);
		for (int column = 0; column < tile.side * tile.side; column++) {
			close(tile, column, level, 0);
			for (int i = 0; i < runs.size(); i++) {
				to.add(runs.getLong(i));
			}
			to.endColumn(tile.biome(column));
		}
		return to.finish();
	}

	/** @return above which height all of a column is that can be seen from the side, no matter which level is there */
	int lowestOpening(Columns tile, int column, int level) {
		if (tile.first(column) == tile.end(column)) {
			return tile.isKnown(column) ? 0 : Integer.MAX_VALUE;
		}
		close(tile, column, level, SPARE);
		int lowest = 0;
		long above = 0;
		for (int i = 0; i < runs.size(); i++) {
			long run = runs.getLong(i);
			lowest = Run.isClear(run) ? Run.bottom(run) : Run.isOpen(above, run) ? Run.top(run) : lowest;
			above = run;
		}
		return Run.bottom(above) > 0 ? 0 : lowest;
	}

	/** @param spare by how many cells a cave has to miss the limits */
	private void close(Columns tile, int column, int level, int spare) {
		runs.clear();
		long above = 0;
		// Where the solid blocks begin that lie on whatever comes next
		int roof = 0;
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			if (above != 0 && isClosed(above, run, roof, level, spare)) {
				// A lake in a cave goes with it
				above = Run.withBottom(above, Run.isClear(run) ? Run.bottom(run) : Run.top(run));
				runs.set(runs.size() - 1, above);
				if (Run.isClear(run)) {
					continue;
				}
			} else if (Run.isOpen(above, run)) {
				roof = Run.top(run);
			}
			runs.add(run);
			above = run;
		}
	}

	/**
	 * @param above the last run above the gap, and the first one below it
	 * @param roof where the solid blocks on the gap begin
	 */
	private boolean isClosed(long above, long below, int roof, int level, int spare) {
		int end = Run.bottom(above);
		return end > Run.top(below) && !Run.isClear(above) && Run.isDark(below) && end + spare << level <= sea
				&& roof - end - spare << level >= LEAST_ROOF;
	}
}
