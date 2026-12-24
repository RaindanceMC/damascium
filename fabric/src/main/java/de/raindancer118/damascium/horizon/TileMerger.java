package de.raindancer118.damascium.horizon;

/**
 * Makes cells twice as large: eight become one, which is solid if any of them was. See docs/proof/horizon.md, 2. Not for several threads at
 * once.
 */
final class TileMerger {
	private static final int COLUMNS = 4;

	/** The four columns that become one. */
	private final int[] columns = new int[COLUMNS];
	/** In each of them the first run that is not above the two cells at hand. */
	private final int[] at = new int[COLUMNS];
	/** What each of them has in the two cells at hand, 0 for nothing. */
	private final long[] found = new long[COLUMNS];
	private Columns from;
	private int level;
	/** Of those that end in the cells at hand: how light it is above them, how many they are, and all their shades together. */
	private int light;
	private int ends;
	private int shades;
	/** The highest surface of water that ends there, in blocks. */
	private int surface;

	/**
	 * @param level of the tile
	 * @return a quarter as many columns, each twice as wide
	 */
	Columns merge(Columns tile, int level) {
		from = tile;
		this.level = level;
		var to = new Columns.Writer(tile.side / 2);
		for (int z = 0; z < tile.side; z += 2) {
			for (int x = 0; x < tile.side; x += 2) {
				mergeColumns(z * tile.side + x, to);
			}
		}
		from = null;
		return to.finish();
	}

	/** @param corner the first of the four */
	private void mergeColumns(int corner, Columns.Writer to) {
		int height = -1;
		int biome = Columns.UNKNOWN;
		for (int i = 0; i < COLUMNS; i++) {
			columns[i] = corner + (i & 1) + (i >> 1) * from.side;
			int first = from.first(columns[i]);
			at[i] = first;
			int top = first == from.end(columns[i]) ? 0 : Run.top(from.run(first));
			if (top > height && from.isKnown(columns[i])) {
				height = top;
				biome = from.biome(columns[i]);
			}
		}
		// Whether there is a gap above
		boolean isOpen = true;
		boolean isBelowSolid = false;
		for (int top = height + 1 >> 1; top > 0;) {
			look(top - 1);
			long best = best();
			int bottom = lastAlike(top - 1);
			if (best != 0) {
				if (isOpen && light < Run.FAINT && isLit(2 * top)) {
					light |= Run.FAINT;
				}
				int detail = isBelowSolid ? 0 : Run.isClear(best) ? drop(top) : shade(corner);
				to.add(Run.of(bottom, top, Run.look(best), detail, isBelowSolid ? 0 : light, isOpen ? Run.cover(best) : 0,
						Run.isClear(best)));
			}
			isOpen = best == 0;
			isBelowSolid = !isOpen && !Run.isClear(best);
			top = bottom;
		}
		to.endColumn(biome);
	}

	/** @return as in {@link Run#drop}, for a clear cell that ends at this height */
	private int drop(int top) {
		return surface == 0 ? 0 : ((top << level + 1) - surface) / Run.dropStep(level + 1);
	}

	/**
	 * The mean of all that end here. It is rounded up in some columns and down in others, or else it would get darker with every level.
	 */
	private int shade(int corner) {
		int place = corner % from.side / 2 + corner / from.side;
		int part = 2 * (place & COLUMNS - 1) + 1;
		return ends == 0 ? 0 : (2 * COLUMNS * shades + part * ends) / (2 * COLUMNS * ends);
	}

	/** Finds what is in the two cells of each column that become this one: what {@link #counts} most, then what is higher. */
	private void look(int cell) {
		light = 0;
		ends = 0;
		shades = 0;
		surface = 0;
		for (int i = 0; i < COLUMNS; i++) {
			found[i] = 0;
			int end = from.end(columns[i]);
			while (at[i] < end && Run.bottom(from.run(at[i])) >= 2 * cell + 2) {
				at[i]++;
			}
			for (int next = at[i]; next < end && Run.top(from.run(next)) > 2 * cell; next++) {
				long run = from.run(next);
				if (Run.top(run) <= 2 * cell + 2) {
					light = brighter(light, Run.light(run));
					ends++;
					shades += Run.shade(run);
					if (Run.isClear(run)) {
						surface = Math.max(surface, (Run.top(run) << level) - Run.drop(run) * Run.dropStep(level));
					}
				}
				if (counts(run) > counts(found[i])) {
					found[i] = run;
				}
			}
		}
	}

	/** @return whether the gap above this height sees the sky in any of the columns */
	private boolean isLit(int height) {
		for (int i = 0; i < COLUMNS; i++) {
			int floor = at[i];
			while (floor < from.end(columns[i]) && Run.top(from.run(floor)) > height) {
				floor++;
			}
			if (floor == from.end(columns[i]) || !Run.isDark(from.run(floor))) {
				return true;
			}
		}
		return false;
	}

	private static int brighter(int one, int other) {
		return Math.max(one & 0x0F, other & 0x0F) | Math.max(one & 0xF0, other & 0xF0);
	}

	/** What can be seen counts more than what is buried, and that more than water. */
	private static int counts(long run) {
		if (run == 0) {
			return 0;
		}
		return Run.isClear(run) ? 1 : Run.look(run) == Run.BURIED ? 2 : 3;
	}

	/** @return of those that {@link #counts} most the one that looks like most of the others */
	private long best() {
		int highest = 0;
		for (long run : found) {
			highest = Math.max(highest, counts(run));
		}
		long best = 0;
		int most = 0;
		for (long run : found) {
			if (run == 0 || counts(run) < highest) {
				continue;
			}
			int alike = 0;
			for (long other : found) {
				alike += other != 0 && looksLike(run, other) ? 1 : 0;
			}
			if (alike > most) {
				most = alike;
				best = run;
			}
		}
		return best;
	}

	private static boolean looksLike(long one, long other) {
		return Run.look(one) == Run.look(other) && Run.cover(one) == Run.cover(other) && Run.isClear(one) == Run.isClear(other);
	}

	/** @return the lowest cell down to which all four columns go on as in this one */
	private int lastAlike(int cell) {
		int last = 0;
		for (int i = 0; i < COLUMNS; i++) {
			last = Math.max(last, lastAlike(i, cell));
		}
		return last;
	}

	private int lastAlike(int i, int cell) {
		if (at[i] == from.end(columns[i])) {
			return 0;
		}
		long run = from.run(at[i]);
		if (Run.top(run) >= 2 * cell + 2 && Run.bottom(run) <= 2 * cell) {
			return Run.bottom(run) + 1 >> 1;
		}
		// Either there is nothing here and it begins further down, or it ends here
		return Run.top(run) <= 2 * cell ? Run.top(run) + 1 >> 1 : cell;
	}
}
