package de.raindancer118.damascium.horizon;

import java.util.Arrays;
import java.util.Objects;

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
	/** What stands between the runs without hiding anything, like grass. Null if there is nothing, and always for coarser tiles. */
	final Columns plants;

	private Columns(int side, int[] starts, long[] runs, int[] biomes, Columns plants) {
		this.side = side;
		this.starts = starts;
		this.runs = runs;
		this.biomes = biomes;
		this.plants = plants;
	}

	/** @return columns that nobody knows anything about */
	static Columns unknown(int side) {
		var biomes = new int[side * side];
		Arrays.fill(biomes, UNKNOWN);
		return new Columns(side, new int[side * side + 1], new long[0], biomes, null);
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
		return to.finish(plantsWith(parts));
	}

	private Columns plantsWith(Columns[] parts) {
		if (plants == null && Arrays.stream(parts).allMatch(part -> part == null || part.plants == null)) {
			return null;
		}
		var theirs = Arrays.stream(parts).map(part -> part == null ? null : orNothing(part.plants, part.side)).toArray(Columns[]::new);
		return orNothing(plants, side).with(theirs);
	}

	private static Columns orNothing(Columns plants, int side) {
		return plants == null ? unknown(side) : plants;
	}

	/** Takes the columns one after the other. */
	static final class Writer {
		private final int side;
		private final int[] starts;
		private final int[] biomes;
		private long[] runs;
		private final boolean isForPlants;
		private int columns;
		private int count;

		Writer(int side) {
			this(side, false);
		}

		/** @param isForPlants whether they become {@link Columns#plants}, which only are one run if everything about them is the same */
		Writer(int side, boolean isForPlants) {
			this.side = side;
			this.isForPlants = isForPlants;
			starts = new int[side * side + 1];
			biomes = new int[side * side];
			runs = new long[2 * side * side];
		}

		/** Adds a run below those that the column already has. */
		void add(long run) {
			if (hasAny() && (isForPlants ? Run.areAlike(last(), run) : Run.belongTogether(last(), run))) {
				extendTo(Run.bottom(run));
			} else {
				append(run);
			}
		}

		private void append(long run) {
			if (count == runs.length) {
				runs = Arrays.copyOf(runs, 2 * count);
			}
			runs[count++] = run;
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
				append(from.run(i));
			}
			endColumn(from.biome(column));
		}

		Columns finish() {
			return finish(null);
		}

		Columns finish(Columns plants) {
			if (columns != side * side) {
				throw new IllegalStateException(columns + " of " + side * side + " columns");
			}
			return new Columns(side, starts, Arrays.copyOf(runs, count), biomes, plants == null || plants.size() == 0 ? null : plants);
		}
	}

	/** @return the same where solid runs that touch each other are one, with the light above it */
	Columns shape() {
		var to = new Writer(side);
		for (int column = 0; column < side * side; column++) {
			for (int i = first(column); i < end(column); i++) {
				to.add(Run.isClear(run(i)) ? run(i) : Run.plain(run(i)));
			}
			to.endColumn(biome(column));
		}
		return to.finish();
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

	/**
	 * @param cells how many of them there are along each axis
	 * @return one bit for each, x first, that says whether all of its columns are known
	 */
	int knownCells(int cells) {
		int known = (1 << cells * cells) - 1;
		int size = side / cells;
		for (int column = 0; column < side * side; column++) {
			if (!isKnown(column)) {
				known &= ~(1 << column / side / size * cells + column % side / size);
			}
		}
		return known;
	}

	/** @return how many runs all columns have together, with plants */
	int size() {
		return runs.length + (plants == null ? 0 : plants.size());
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Columns columns && side == columns.side && Arrays.equals(starts, columns.starts)
				&& Arrays.equals(runs, columns.runs) && Arrays.equals(biomes, columns.biomes) && Objects.equals(plants, columns.plants);
	}

	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(runs) + Arrays.hashCode(starts);
	}
}
