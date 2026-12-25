package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.function.IntUnaryOperator;

/**
 * {@link Columns} as they are stored. The numbers of blocks and biomes change with the mods, so they only occur in short lists, which are
 * stored by name.
 *
 * @param cells how many runs each column has with its biome in front, and then for each run how many cells are missing above it, how many
 * it has together with its {@link Run#detail}, its place in the list of looks, its light and its place in the list of covers. If there are
 * any plants, they follow in the same way
 */
record TileFormat(byte[] cells, int[] looks, int[] covers, int[] biomes) {
	private static final int SEVEN_BITS = 0x7F;
	private static final int MORE = 0x80;
	/** Below that are the detail and whether the run is clear. */
	private static final int CELLS = 4;

	/** Counts what it has not seen yet. */
	private static final class Numbers {
		private final Int2IntOpenHashMap places = new Int2IntOpenHashMap();
		private final IntArrayList all = new IntArrayList();

		Numbers() {
			places.defaultReturnValue(-1);
		}

		int place(int number) {
			int place = places.get(number);
			if (place < 0) {
				place = all.size();
				places.put(number, place);
				all.add(number);
			}
			return place;
		}
	}

	/** @param lookOfCover gives the look for the number of a cover */
	static TileFormat of(Columns columns, IntUnaryOperator lookOfCover) {
		var looks = new Numbers();
		var covers = new Numbers();
		var biomes = new Numbers();
		var to = new ByteArrayList(columns.size() * 6 + 2 * columns.side * columns.side);
		write(to, columns, looks, covers, biomes, lookOfCover);
		if (columns.plants != null) {
			write(to, columns.plants, looks, covers, biomes, lookOfCover);
		}
		return new TileFormat(to.toByteArray(), looks.all.toIntArray(), covers.all.toIntArray(), biomes.all.toIntArray());
	}

	private static void write(ByteArrayList to, Columns columns, Numbers looks, Numbers covers, Numbers biomes,
			IntUnaryOperator lookOfCover) {
		for (int column = 0; column < columns.side * columns.side; column++) {
			// Nobody knows it: 0
			write(to, columns.isKnown(column) ? biomes.place(columns.biome(column)) + 1 : 0);
			write(to, columns.end(column) - columns.first(column));
			int above = Run.MOST_HEIGHT;
			for (int i = columns.first(column); i < columns.end(column); i++) {
				long run = columns.run(i);
				write(to, above - Run.top(run));
				write(to, Run.top(run) - Run.bottom(run) << CELLS | Run.detail(run) << 1 | (Run.isClear(run) ? 1 : 0));
				write(to, looks.place(Run.look(run)));
				to.add((byte) Run.light(run));
				write(to, Run.cover(run) == 0 ? 0 : covers.place(lookOfCover.applyAsInt(Run.cover(run))) + 1);
				above = Run.bottom(run);
			}
		}
	}

	private static void write(ByteArrayList to, int number) {
		int rest = number;
		while (rest > SEVEN_BITS) {
			to.add((byte) (rest | MORE));
			rest >>>= 7;
		}
		to.add((byte) rest);
	}

	/** Goes through the bytes. */
	private final class Reader {
		private int at;

		int number() {
			int number = 0;
			for (int shift = 0;; shift += 7) {
				int next = cells[at++];
				number |= (next & SEVEN_BITS) << shift;
				if (next >= 0) {
					return number;
				}
			}
		}

		int plainByte() {
			return cells[at++] & 0xFF;
		}

		boolean hasMore() {
			return at < cells.length;
		}
	}

	/**
	 * @param coverOf the other way round than in {@link #of}
	 * @throws IndexOutOfBoundsException if there are too few bytes for a tile
	 * @throws IllegalArgumentException if runs are not one below the other
	 */
	Columns columns(int side, IntUnaryOperator coverOf) {
		var from = new Reader();
		var to = columns(from, side, coverOf, false);
		return to.finish(from.hasMore() ? columns(from, side, coverOf, true).finish() : null);
	}

	private Columns.Writer columns(Reader from, int side, IntUnaryOperator coverOf, boolean arePlants) {
		var to = new Columns.Writer(side, arePlants);
		for (int column = 0; column < side * side; column++) {
			int biome = from.number();
			int above = Run.MOST_HEIGHT;
			for (int i = from.number(); i > 0; i--) {
				int top = above - from.number();
				int cells = from.number();
				int bottom = top - (cells >> CELLS);
				// The bytes may come from a stranger, and everybody else trusts this order
				if (top > above || bottom >= top || bottom < 0) {
					throw new IllegalArgumentException("A run from " + top + " to " + bottom + " below " + above);
				}
				int detail = cells >> 1 & Run.MOST_SHADE;
				int look = looks[from.number()];
				int light = from.plainByte();
				int cover = from.number();
				to.add(Run.of(bottom, top, look, detail, light, cover == 0 ? 0 : coverOf.applyAsInt(covers[cover - 1]), (cells & 1) != 0));
				above = bottom;
			}
			to.endColumn(biome == 0 ? Columns.UNKNOWN : biomes[biome - 1]);
		}
		return to;
	}
}
