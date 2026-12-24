package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.FarTextures;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;

/**
 * Finds the faces of a tile, and makes one out of all that lie next to each other and look the same. See docs/proof/horizon.md, 4. Not for
 * several threads at once.
 */
final class TileMesher {
	/** What the runs look like. */
	interface Looks {
		/**
		 * @param column of the tile, for the biome
		 * @param side one of those in {@link FarFaces}
		 * @param shade how much the blocks next to it darken it, as in {@link Run#shade}
		 * @return red in the lowest byte, alpha in the highest
		 */
		int color(long run, int column, int side, int shade);

		/** @return the number that shader packs know it by */
		int material(long run, int side);

		/** @return its number in {@link FarTextures}, or 0 for none */
		int texture(long run, int side);
	}

	/** Above everything. */
	private static final int SKY = Run.MOST_HEIGHT + 1;
	/** How far the sides at an edge go below the lowest opening there, in cells. */
	private static final int BELOW = 2;

	// Of a face: where it is in its row, which look it has, how light it is, and between which heights it stands. A row sorted by that has
	// those next to each other that can become one
	private static final int PLACE_BITS = 6;
	private static final int LOOK_BITS = 16;
	private static final int LIGHT_BITS = 8;
	private static final int HEIGHT_BITS = 13;
	private static final int LIGHT = PLACE_BITS + LOOK_BITS;
	private static final int LOW = LIGHT + LIGHT_BITS;
	private static final int HIGH = LOW + HEIGHT_BITS;

	private final Caves caves;
	/** Where that is in the number of a look. */
	private static final int DROP = 56;

	/** How light it is below the lowest blocks. */
	private final int lightOfVoid;

	/** Faces that hide what is behind them, and the others. */
	final FarFaces solid = new FarFaces();
	final FarFaces clear = new FarFaces();

	private final Long2IntOpenHashMap numbers = new Long2IntOpenHashMap();
	private final LongArrayList known = new LongArrayList();
	private final LongArrayList solidRow = new LongArrayList();
	private final LongArrayList clearRow = new LongArrayList();
	private Looks looks;
	private Columns tile;
	private int level;
	private int scale;
	/** Where faces end in any case, at each multiple of this. */
	private int longest;
	private int side;

	TileMesher(boolean hasSky, int sea) {
		caves = new Caves(sea);
		lightOfVoid = hasSky ? 0xF0 : 0;
		numbers.defaultReturnValue(-1);
	}

	/**
	 * Leaves the faces in {@link #solid} and {@link #clear}, with places in blocks from the lowest corner of the tile.
	 *
	 * @param neighbours the tiles of the same level in the north, south, west and east, null for one that nobody knows
	 * @param staysInSections whether no face may go from one section into the next, because some of them may be near
	 */
	void mesh(Looks looks, Columns tile, int level, Columns[] neighbours, boolean staysInSections) {
		this.looks = looks;
		this.tile = caves.close(tile, level);
		this.level = level;
		scale = 1 << level;
		longest = staysInSections ? Math.max(1, ChunkScan.SIDE >> level) : SKY;
		numbers.clear();
		known.clear();
		solid.clear();
		clear.clear();
		level(FarFaces.UP);
		level(FarFaces.DOWN);
		for (side = FarFaces.NORTH; side <= FarFaces.EAST; side++) {
			upright(neighbours[side - FarFaces.NORTH]);
		}
		this.looks = null;
		this.tile = null;
	}

	// What looks up or down

	/** Rectangles that may go on in the next row. */
	private final class Open {
		private final FarFaces to;
		private long[] keys = new long[64];
		private int[] lengths = new int[64];
		private int[] starts = new int[64];
		private int count;
		private long[] nextKeys = new long[64];
		private int[] nextLengths = new int[64];
		private int[] nextStarts = new int[64];

		Open(FarFaces to) {
			this.to = to;
		}

		/** @param faces of this row, gets sorted */
		void row(LongArrayList faces, int z) {
			long[] all = faces.elements();
			int size = faces.size();
			Arrays.sort(all, 0, size);
			if (nextKeys.length < size) {
				nextKeys = new long[2 * size];
				nextLengths = new int[2 * size];
				nextStarts = new int[2 * size];
			}
			int next = 0;
			int old = 0;
			while (z % longest == 0 && old < count) {
				close(old++, z);
			}
			for (int i = 0; i < size;) {
				int length = alike(all, i, size);
				long key = all[i];
				while (old < count && keys[old] < key) {
					close(old++, z);
				}
				boolean goesOn = old < count && keys[old] == key && lengths[old] == length;
				nextKeys[next] = key;
				nextLengths[next] = length;
				nextStarts[next++] = goesOn ? starts[old++] : z;
				i += length;
			}
			while (old < count) {
				close(old++, z);
			}
			count = next;
			swap();
		}

		private void swap() {
			long[] freeKeys = keys;
			int[] freeLengths = lengths;
			int[] freeStarts = starts;
			keys = nextKeys;
			lengths = nextLengths;
			starts = nextStarts;
			nextKeys = freeKeys;
			nextLengths = freeLengths;
			nextStarts = freeStarts;
		}

		private void close(int i, int z) {
			long face = keys[i];
			add(to, face, place(face), low(face), starts[i], lengths[i], z - starts[i]);
		}
	}

	private final Open openSolid = new Open(solid);
	private final Open openClear = new Open(clear);

	private void level(int side) {
		this.side = side;
		for (int z = 0; z <= tile.side; z++) {
			solidRow.clear();
			clearRow.clear();
			for (int x = 0; z < tile.side && x < tile.side; x++) {
				if (side == FarFaces.UP) {
					tops(z * tile.side + x, x);
				} else {
					bottoms(z * tile.side + x, x);
				}
			}
			openSolid.row(solidRow, z);
			openClear.row(clearRow, z);
		}
	}

	private void tops(int column, int x) {
		int above = SKY;
		boolean isAboveClear = false;
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			boolean isClear = Run.isClear(run);
			int top = Run.top(run);
			if (above > top || isAboveClear && !isClear) {
				(isClear ? clearRow : solidRow).add(face(top, top, Run.light(run), look(run, column, Run.shade(run), Run.drop(run)), x));
			}
			above = Run.bottom(run);
			isAboveClear = isClear;
		}
	}

	private void bottoms(int column, int x) {
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			int bottom = Run.bottom(run);
			boolean isLast = i + 1 == tile.end(column);
			long below = isLast ? 0 : tile.run(i + 1);
			boolean touches = isLast ? bottom == 0 : Run.top(below) == bottom;
			if (touches && (isLast || Run.isClear(run) || !Run.isClear(below))) {
				continue;
			}
			(Run.isClear(run) ? clearRow : solidRow)
					.add(face(bottom, bottom, isLast ? lightOfVoid : Run.light(below), look(run, column, 0, 0), x));
		}
	}

	// What looks to one of the four sides

	private void upright(Columns neighbour) {
		int floor = edgeFloor(neighbour);
		boolean isAlongX = side <= FarFaces.SOUTH;
		int before = side == FarFaces.NORTH || side == FarFaces.WEST ? -1 : 1;
		for (int row = 0; row < tile.side; row++) {
			solidRow.clear();
			clearRow.clear();
			int next = row + before;
			boolean isEdge = next < 0 || next == tile.side;
			for (int place = 0; place < tile.side; place++) {
				int column = isAlongX ? row * tile.side + place : place * tile.side + row;
				var behind = isEdge ? neighbour : tile;
				int behindColumn = isEdge ? atEdge(place, true) : isAlongX ? next * tile.side + place : place * tile.side + next;
				if (behind == null || !behind.isKnown(behindColumn)) {
					alone(column, isEdge ? floor : caves.lowestOpening(tile, column, level) - BELOW, place);
				} else {
					between(column, behind, behindColumn, isEdge ? floor : SKY, place);
				}
			}
			write(solidRow, solid, row);
			write(clearRow, clear, row);
		}
	}

	/** Nobody knows what is behind it, so all solid cells show their sides down to where nobody can see them. */
	private void alone(int column, int floor, int place) {
		int light = lightOfVoid;
		long above = 0;
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			light = Run.isOpen(above, run) ? Run.light(run) : light;
			show(column, Math.max(floor, Run.bottom(run)), Run.top(run), light, false, false, place);
			above = run;
		}
	}

	/**
	 * Adds what a column shows next to another one.
	 *
	 * @param hidden down to there it also shows its sides where the other one is solid, because the tile behind this edge may have another level
	 */
	private void between(int column, Columns next, int neighbour, int hidden, int place) {
		int above = SKY;
		int light = lightOfVoid;
		long last = 0;
		for (int i = next.first(neighbour); i < next.end(neighbour); i++) {
			long run = next.run(i);
			light = Run.isOpen(last, run) ? Run.light(run) : light;
			show(column, Run.top(run), above, Run.light(run), true, !Run.isClear(run), place);
			if (Run.isClear(run)) {
				boolean isLast = i + 1 == next.end(neighbour);
				show(column, Run.bottom(run), Run.top(run), isLast ? lightOfVoid : Run.light(next.run(i + 1)), false, false, place);
			} else {
				show(column, Math.max(hidden, Run.bottom(run)), Run.top(run), light, false, false, place);
			}
			above = Run.bottom(run);
			last = run;
		}
		show(column, 0, above, lightOfVoid, true, false, place);
	}

	/**
	 * Adds what a column shows between two heights.
	 *
	 * @param isOnGround whether there is something solid right below
	 */
	private void show(int column, int from, int to, int light, boolean alsoClear, boolean isOnGround, int place) {
		if (from >= to) {
			return;
		}
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			if (Run.top(run) <= from) {
				return;
			}
			int low = Math.max(from, Run.bottom(run));
			int high = Math.min(to, Run.top(run));
			if (low < high && (alsoClear || !Run.isClear(run))) {
				int shade = isOnGround && low == from && !Run.isClear(run) ? shadeOnGround(scale * (high - low)) : 0;
				int look = look(run, column, Math.max(shade, Run.shade(run)), 0);
				for (int end; low < high; low = end) {
					end = Math.min(high, (low / longest + 1) * longest);
					(Run.isClear(run) ? clearRow : solidRow).add(face(low, end, light, look, place));
				}
			}
		}
	}

	/** @return how much the ground darkens a side of so many blocks. Only the lowest one loses anything, and that is a fifth */
	private static int shadeOnGround(int blocks) {
		return Math.round(Run.MOST_SHADE / (3F * blocks));
	}

	/** @return how far the sides at the edge of the tile go down */
	private int edgeFloor(Columns neighbour) {
		int lowest = SKY;
		for (int place = 0; place < tile.side; place++) {
			lowest = Math.min(lowest, caves.lowestOpening(tile, atEdge(place, false), level));
			if (neighbour != null) {
				lowest = Math.min(lowest, caves.lowestOpening(neighbour, atEdge(place, true), level));
			}
		}
		return Math.max(0, lowest - BELOW);
	}

	/** @return the column at the edge that this side is about, or the one that touches it in the next tile */
	private int atEdge(int place, boolean isNext) {
		boolean isFirst = (side == FarFaces.NORTH || side == FarFaces.WEST) != isNext;
		int row = isFirst ? 0 : tile.side - 1;
		return side <= FarFaces.SOUTH ? row * tile.side + place : place * tile.side + row;
	}

	private void write(LongArrayList faces, FarFaces to, int row) {
		long[] all = faces.elements();
		int size = faces.size();
		Arrays.sort(all, 0, size);
		for (int i = 0; i < size;) {
			int length = alike(all, i, size);
			add(to, all[i], place(all[i]), low(all[i]), row, length, high(all[i]) - low(all[i]));
			i += length;
		}
	}

	// Faces as numbers

	/** @return how many places in a row look like the one at i */
	private int alike(long[] faces, int i, int size) {
		int length = 1;
		while (i + length < size && faces[i + length] == faces[i] + length && (place(faces[i]) + length) % longest != 0) {
			length++;
		}
		return length;
	}

	private static long face(int low, int high, int light, int look, int place) {
		return (long) high << HIGH | (long) low << LOW | (long) light << LIGHT | (long) look << PLACE_BITS | place;
	}

	private static int place(long face) {
		return (int) face & (1 << PLACE_BITS) - 1;
	}

	private static int low(long face) {
		return (int) (face >>> LOW) & (1 << HEIGHT_BITS) - 1;
	}

	private static int high(long face) {
		return (int) (face >>> HIGH) & (1 << HEIGHT_BITS) - 1;
	}

	/** @return a number for the color, the texture and the material of a run on this side, and how far below its cell the face is */
	private int look(long run, int column, int shade, int drop) {
		long color = Integer.toUnsignedLong(looks.color(run, column, side, shade));
		long look = (long) drop << DROP | color << 24 | (long) looks.texture(run, side) << 8 | looks.material(run, side);
		int number = numbers.get(look);
		if (number < 0) {
			// Those beyond look like the last one that had room
			number = Math.min(known.size(), (1 << LOOK_BITS) - 1);
			numbers.put(look, number);
			if (number == known.size()) {
				known.add(look);
			}
		}
		return number;
	}

	/** @param row which of them it stands in, z for all but west and east */
	private void add(FarFaces to, long face, int place, int height, int row, int along, int across) {
		long look = known.getLong((int) (face >>> PLACE_BITS) & (1 << LOOK_BITS) - 1);
		boolean isAlongX = side <= FarFaces.SOUTH;
		int behind = side == FarFaces.SOUTH || side == FarFaces.EAST ? row + 1 : row;
		int drop = (int) (look >>> DROP) * Run.dropStep(level);
		to.add(side, scale * (isAlongX ? place : behind), scale * height - drop, scale * (isAlongX ? behind : place), scale * along, scale * across,
				(int) (face >>> LIGHT) & 0xFF, (int) look & 0xFF, (int) (look >> 24), (int) (look >> 8) & 0xFFFF);
	}
}
