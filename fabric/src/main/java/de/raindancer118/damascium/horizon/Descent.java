package de.raindancer118.damascium.horizon;

/**
 * Goes through the runs of one column after the other from the top to the bottom, and never looks at any of them again that it has passed.
 */
final class Descent {
	/** Above everything. */
	static final int SKY = Run.MOST_HEIGHT + 1;

	private Columns columns;
	private int next;
	private int end;

	/** @param columns null if nobody knows them. Nothing is solid there */
	void open(Columns columns, int column) {
		this.columns = columns;
		next = columns == null ? 0 : columns.first(column);
		end = columns == null ? 0 : columns.end(column);
	}

	/** Passes everything that begins above this height. */
	void lower(int height) {
		while (next < end && Run.bottom(columns.run(next)) > height) {
			next++;
		}
	}

	/** @return the place of the first run that has not been passed, for {@link #run} */
	int next() {
		return next;
	}

	int end() {
		return end;
	}

	long run(int i) {
		return columns.run(i);
	}

	/** Passes everything above this height. */
	boolean isSolid(int height) {
		lower(height);
		return next < end && Run.top(run(next)) > height && !Run.isClear(run(next));
	}

	/** @return up to where the highest solid cells below this height go, 0 if there are none */
	int solidBelow(int height) {
		for (int i = next; i < end; i++) {
			long run = run(i);
			if (!Run.isClear(run) && Run.bottom(run) < height) {
				return Math.min(height, Run.top(run));
			}
		}
		return 0;
	}

	/**
	 * @param height not above the one that was given to {@link #lower}
	 * @return up to which height the column goes on as it is at this one, or anything above what was passed. Negative if it is not solid
	 */
	int solidUntil(int height) {
		int above = SKY;
		int top = SKY;
		for (int i = next; i < end; i++) {
			long run = run(i);
			if (Run.isClear(run)) {
				continue;
			}
			top = Run.top(run) == above ? top : Run.top(run);
			if (height >= Run.top(run)) {
				break;
			}
			if (height >= Run.bottom(run)) {
				return top;
			}
			above = Run.bottom(run);
		}
		return -above;
	}

	/** @return how many cells between two heights are solid */
	int solidCells(int low, int high) {
		int cells = 0;
		for (int i = next; i < end && Run.top(run(i)) > low; i++) {
			long run = run(i);
			cells += Run.isClear(run) ? 0 : Math.max(0, Math.min(high, Run.top(run)) - Math.max(low, Run.bottom(run)));
		}
		return cells;
	}
}
