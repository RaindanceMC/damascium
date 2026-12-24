package de.raindancer118.damascium.horizon;

import java.util.Arrays;

/** A square of columns, each a list of {@link Run}s from the top to the bottom. Never changes. */
final class Columns {
	/** Instead of a biome where nobody has seen what is there. */
	static final int UNKNOWN = -1;

	/** How many columns there are along each axis. */
	final int side;
	/** Where the runs of each column begin, and the end of the last one. Columns go along x first. */
	private final int[] starts;
	private final long[] runs;
	/** The biome at the top of each column. */
	private final int[] biomes;

	private Columns(int side, int[] starts, long[] runs, int[] biomes) {
		this.side = side;
		this.starts = starts;
		this.runs = runs;
		this.biomes = biomes;
	}

	/** @return columns that nobody knows anything about */
	static Columns unknown(int side) {
		var biomes = new int[side * side];
		Arrays.fill(biomes, UNKNOWN);
		return new Columns(side, new int[side * side + 1], new long[0], biomes);
	}

	/** @param parts squares that cover all of it, along x first. Where one is null, everything stays as it is */
	Columns with(Columns[] parts) {
		int across = (int) Math.sqrt(parts.length);
		int partSide = side / across;
		var to = new Writer(side);
		for (int z = 0; z < side; z++) {
			for (int x = 0; x < side; x++) {
				var part = parts[z / partSide * across + x / partSide];
				if (part == null) {
					to.copyColumn(this, z * side + x);
				} else {
					to.copyColumn(part, z % partSide * partSide + x % partSide);
				}
			}
		}
		return to.finish();
	}

	/** Takes the columns one after the other. */
	static final class Writer {
		private final int side;
		private final int[] starts;
		private final int[] biomes;
		private long[] runs;
		private int columns;
		private int count;

		Writer(int side) {
			this.side = side;
			starts = new int[side * side + 1];
			biomes = new int[side * side];
			runs = new long[2 * side * side];
		}

		/** Adds a run below those that the column already has. */
		void add(long run) {
			if (count == runs.length) {
				runs = Arrays.copyOf(runs, 2 * count);
			}
			if (count > starts[columns] && Run.belongTogether(runs[count - 1], run)) {
				runs[count - 1] = Run.withBottom(runs[count - 1], Run.bottom(run));
			} else {
				runs[count++] = run;
			}
		}

		/** The last run gets longer. */
		void extendTo(int bottom) {
			runs[count - 1] = Run.withBottom(runs[count - 1], bottom);
		}

		/** @return whether the column has any runs yet */
		boolean hasAny() {
			return count > starts[columns];
		}

		long last() {
			return runs[count - 1];
		}

		void endColumn(int biome) {
			biomes[columns++] = biome;
			starts[columns] = count;
		}

		void copyColumn(Columns from, int column) {
			for (int i = from.first(column); i < from.end(column); i++) {
				add(from.run(i));
			}
			endColumn(from.biome(column));
		}

		Columns finish() {
			if (columns != side * side) {
				throw new IllegalStateException(columns + " of " + side * side + " columns");
			}
			return new Columns(side, starts, Arrays.copyOf(runs, count), biomes);
		}
	}

	/** @return where the runs of a column begin, for {@link #run} */
	int first(int column) {
		return starts[column];
	}

	int end(int column) {
		return starts[column + 1];
	}

	long run(int i) {
		return runs[i];
	}

	int biome(int column) {
		return biomes[column];
	}

	boolean isKnown(int column) {
		return biomes[column] != UNKNOWN;
	}

	/** @return how many runs all columns have together */
	int size() {
		return runs.length;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Columns columns && side == columns.side && Arrays.equals(starts, columns.starts)
				&& Arrays.equals(runs, columns.runs) && Arrays.equals(biomes, columns.biomes);
	}

	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(runs) + Arrays.hashCode(starts);
	}
}
