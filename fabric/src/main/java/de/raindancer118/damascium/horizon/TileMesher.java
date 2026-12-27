package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.FarFaces;
import de.raindancer118.damascium.engine.FarTextures;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Finds the faces of a tile, and makes one out of all that lie next to each other and look the same. See docs/proof/horizon.md, 4. Not for
 * several threads at once.
 */
final class TileMesher {
	/** What the runs look like. */
	interface Looks {
		int ALONG_X = 1;
		int ALONG_Z = 2;

		/**
		 * @param column of the tile, for the biome
		 * @param side one of those in {@link FarFaces}
		 * @param shade how much the blocks next to it darken it, as in {@link Run#shade}, if {@link Edges} do not say it better
		 * @return red in the lowest byte, alpha in the highest
		 */
		int color(long run, int column, int side, int shade);

		/** @return whether corners between blocks are darker */
		boolean isSmooth();

		/** @return the number that shader packs know it by */
		int material(long run, int side);

		/** @return its number in {@link FarTextures}, or 0 for none */
		int texture(long run, int side);

		/** @return which sheets one of the {@link Columns#plants} becomes: {@link #ALONG_X}, {@link #ALONG_Z}, both or 0 for none */
		int sheets(long plant);

		/** @return as {@link #color} */
		int plantColor(long plant, int column);

		/** @return as {@link #texture}, never 0 if there are any sheets */
		int plantTexture(long plant);
	}

	private static final int SKY = Descent.SKY;
	/** How far the sides at an edge go below the lowest opening there, in cells. */
	private static final int BELOW = 2;
	/** For {@link #mesh}, if faces may be as long as the tile. */
	static final int UNLIMITED = SKY;
	/** What shader packs take plants for: grass. */
	private static final int PLANT = 13;

	// Of a face: its edges, where it is in its row, which look it has, how light it is, and between which heights it stands. A row
	// sorted by that has those next to each other that can become one
	private static final int PLACE_BITS = 6;
	private static final int LOOK_BITS = 16;
	private static final int LIGHT_BITS = 8;
	private static final int HEIGHT_BITS = 13;
	private static final int LOOK = Edges.BITS + PLACE_BITS;
	private static final int LIGHT = LOOK + LOOK_BITS;
	private static final int LOW = LIGHT + LIGHT_BITS;
	private static final int HIGH = LOW + HEIGHT_BITS;

	/** Where {@link Run#drop} is in the number of a look. */
	private static final int DROP = 56;

	private final Caves caves;
	/** How light it is below the lowest blocks. */
	private final int lightOfVoid;

	/** Faces that hide what is behind them, and the others. */
	final FarFaces solid = new FarFaces();
	final FarFaces clear = new FarFaces();
	/** Sheets through the middle of blocks, with holes. Each one looks south or east and stands there at the side of its blocks. */
	final FarFaces plants = new FarFaces();

	private final Long2IntOpenHashMap numbers = new Long2IntOpenHashMap();
	private final LongArrayList known = new LongArrayList();
	private final LongArrayList solidRow = new LongArrayList();
	private final LongArrayList clearRow = new LongArrayList();
	private Looks looks;
	private Columns tile;
	/** What is solid in the tile, no matter what it looks like. Below the ground, most runs only touch others. */
	private Columns shape;
	private Columns[] neighbours;
	/** The column whose faces are looked for. */
	private final Descent own = new Descent();
	/** The one in front of a side, and those at its left and right. */
	private final Descent[] front = descents(3);
	/** Those around a top, in the same order as in {@link Edges#of}. */
	private final Descent[] around = descents(8);
	private int level;
	private int scale;
	private boolean hasEdges;
	/** Where faces end in any case, at each multiple of so many cells. */
	private int longest;
	private int side;

	private static Descent[] descents(int count) {
		return Stream.generate(Descent::new).limit(count).toArray(Descent[]::new);
	}

	TileMesher(boolean hasSky, int sea) {
		caves = new Caves(sea);
		lightOfVoid = hasSky ? 0xF0 : 0;
		numbers.defaultReturnValue(-1);
	}

	/** @return how many cells of this level a section has along each axis */
	static int inSections(int level) {
		return Math.max(1, ChunkScan.SIDE >> level);
	}

	/**
	 * Leaves the faces in {@link #solid}, {@link #clear} and {@link #plants}, with places in blocks from the lowest corner of the tile.
	 *
	 * @param neighbours the tiles of the same level in the north, south, west and east, null for one that nobody knows
	 * @param longest no face goes over a multiple of so many cells, because something else may be drawn beyond it: {@link #inSections},
	 * those of one of the {@link Parts}, or {@link #UNLIMITED}
	 */
	void mesh(Looks looks, Columns tile, int level, Columns[] neighbours, int longest) {
		this.looks = looks;
		this.tile = caves.close(tile, level);
		shape = this.tile.shape();
		this.level = level;
		this.neighbours = neighbours;
		scale = 1 << level;
		// One block is less than a pixel wide where there are other levels
		hasEdges = level == 0 && looks.isSmooth();
		this.longest = longest;
		numbers.clear();
		known.clear();
		solid.clear();
		clear.clear();
		plants.clear();
		level(FarFaces.UP);
		level(FarFaces.DOWN);
		for (side = FarFaces.NORTH; side <= FarFaces.EAST; side++) {
			upright(neighbours[side - FarFaces.NORTH]);
		}
		if (level == 0 && tile.plants != null) {
			plants(tile.plants, FarFaces.SOUTH, Looks.ALONG_X);
			plants(tile.plants, FarFaces.EAST, Looks.ALONG_Z);
		}
		this.looks = null;
		this.tile = null;
		shape = null;
		this.neighbours = null;
	}

	// What looks up or down

	/** Rectangles that may go on in the next row. */
	private final class Open {
		private final FarFaces to;
		private long[] keys = new long[64];
		private int[] lengths = new int[64];
		private int[] starts = new int[64];
		private int[] edges = new int[64];
		private int count;
		private long[] nextKeys = new long[64];
		private int[] nextLengths = new int[64];
		private int[] nextStarts = new int[64];
		private int[] nextEdges = new int[64];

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
				nextEdges = new int[2 * size];
			}
			int next = 0;
			int old = 0;
			while (z % longest == 0 && old < count) {
				close(old++, z);
			}
			for (int i = 0; i < size;) {
				int length = alike(all, i, size);
				long key = all[i] & ~Edges.ALL;
				int around = edges(all, i, length);
				while (old < count && keys[old] < key) {
					close(old++, z);
				}
				boolean goesOn = old < count && keys[old] == key && lengths[old] == length && Edges.goOnAbove(edges[old], around);
				nextKeys[next] = key;
				nextLengths[next] = length;
				nextEdges[next] = goesOn ? Edges.above(edges[old], around) : around;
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
			int[] freeEdges = edges;
			keys = nextKeys;
			lengths = nextLengths;
			starts = nextStarts;
			edges = nextEdges;
			nextKeys = freeKeys;
			nextLengths = freeLengths;
			nextStarts = freeStarts;
			nextEdges = freeEdges;
		}

		private void close(int i, int z) {
			long face = keys[i];
			add(to, face, place(face), low(face), starts[i], lengths[i], z - starts[i], edges[i]);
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
					tops(z * tile.side + x, x, z);
				} else {
					bottoms(z * tile.side + x, x);
				}
			}
			openSolid.row(solidRow, z);
			openClear.row(clearRow, z);
		}
	}

	private void tops(int column, int x, int z) {
		if (hasEdges) {
			lookAround(x, z);
		}
		int above = SKY;
		boolean isAboveClear = false;
		for (int i = tile.first(column); i < tile.end(column); i++) {
			long run = tile.run(i);
			boolean isClear = Run.isClear(run);
			int top = Run.top(run);
			if (above > top || isAboveClear && !isClear) {
				int look = look(run, column, level == 0 ? 0 : Run.shade(run), Run.drop(run));
				(isClear ? clearRow : solidRow).add(face(top, top, Run.light(run), look, x) | (isClear ? 0 : edgesOfTop(top)));
			}
			above = Run.bottom(run);
			isAboveClear = isClear;
		}
	}

	private void lookAround(int x, int z) {
		int i = 0;
		for (int step = -1; step <= 1; step += 2) {
			open(around[i++], x + step, z);
		}
		for (int step = -1; step <= 1; step += 2) {
			open(around[i++], x, z + step);
		}
		for (int corner = 0; corner < 4; corner++) {
			open(around[i++], x + 2 * (corner & 1) - 1, z + (corner & 2) - 1);
		}
	}

	/** Nobody knows the tiles across the corners of this one. */
	private void open(Descent to, int x, int z) {
		boolean isInX = x >= 0 && x < tile.side;
		boolean isInZ = z >= 0 && z < tile.side;
		var there = isInX && isInZ ? shape : isInX ? neighbours[z < 0 ? 0 : 1] : isInZ ? neighbours[x < 0 ? 2 : 3] : null;
		to.open(there, Math.floorMod(z, tile.side) * tile.side + Math.floorMod(x, tile.side));
	}

	private int edgesOfTop(int y) {
		return hasEdges
				? Edges.of(around[0].isSolid(y), around[1].isSolid(y), around[2].isSolid(y), around[3].isSolid(y), around[4].isSolid(y),
						around[5].isSolid(y), around[6].isSolid(y), around[7].isSolid(y))
				: 0;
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
			// Blocks or a finer tile may begin there, and what is coarser does not end as high as they do
			boolean isBorder = !isEdge && level > 0 && Math.max(row, next) % longest == 0;
			int hidden = isEdge ? floor : SKY;
			for (int place = 0; place < tile.side; place++) {
				int column = isAlongX ? row * tile.side + place : place * tile.side + row;
				if (isBorder && place % longest == 0) {
					hidden = borderFloor(column, isAlongX ? before * tile.side : before, isAlongX ? 1 : tile.side);
				}
				var behind = isEdge ? neighbour : shape;
				int behindColumn = isEdge ? atEdge(place, true) : isAlongX ? next * tile.side + place : place * tile.side + next;
				if (behind == null || !behind.isKnown(behindColumn)) {
					alone(column, isEdge ? floor : caves.lowestOpening(tile, column, level) - BELOW, place);
				} else {
					findFront(behind, behindColumn, next, place, isEdge);
					between(column, behind, behindColumn, hidden, place);
				}
			}
			write(solidRow, solid, row);
			write(clearRow, clear, row);
		}
	}

	/** @param row where the column in front is, place likewise along the side */
	private void findFront(Columns before, int column, int row, int place, boolean isEdge) {
		boolean isAlongX = side <= FarFaces.SOUTH;
		front[0].open(before, column);
		for (int i = 0; i < 2; i++) {
			int step = 2 * i - 1;
			int next = place + step;
			if (next >= 0 && next < tile.side) {
				front[1 + i].open(before, column + (isAlongX ? step : step * tile.side));
			} else {
				int nearest = next < 0 ? tile.side - 1 : 0;
				// Only the tile across the corner would know
				front[1 + i].open(isEdge ? null : neighbours[isAlongX ? 2 + i : i],
						isAlongX ? row * tile.side + nearest : nearest * tile.side + row);
			}
		}
	}

	/** Nobody knows what is behind it, so all solid cells show their sides down to where nobody can see them. */
	private void alone(int column, int floor, int place) {
		int light = lightOfVoid;
		long above = 0;
		own.open(tile, column);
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
	 * @param hidden down to there it also shows its sides where the other one is solid, because the tile behind this edge may have another
	 * level, or there may be blocks
	 */
	private void between(int column, Columns next, int neighbour, int hidden, int place) {
		int above = SKY;
		int light = lightOfVoid;
		long last = 0;
		own.open(tile, column);
		for (int i = next.first(neighbour); i < next.end(neighbour); i++) {
			long run = next.run(i);
			light = Run.isOpen(last, run) ? Run.light(run) : light;
			show(column, Run.top(run), above, Run.light(run), true, true, place);
			if (Run.isClear(run)) {
				boolean isLast = i + 1 == next.end(neighbour);
				inWater(column, run, isLast ? lightOfVoid : Run.light(next.run(i + 1)), place);
			} else {
				int top = Run.top(run);
				while (i + 1 < next.end(neighbour) && Run.isSolidBelow(run, next.run(i + 1))) {
					run = next.run(++i);
				}
				closeCracks(column, Math.max(hidden, Run.bottom(run)), top, light, place);
			}
			above = Run.bottom(run);
			last = run;
		}
		show(column, 0, above, lightOfVoid, true, true, place);
	}

	/** Adds what a column shows next to something clear, which gets darker with each block. See docs/proof/horizon.md, 5 */
	private void inWater(int column, long water, int atBottom, int place) {
		int low = Run.bottom(water);
		// Most of the time there is only water on both sides
		int highest = own.solidBelow(Run.top(water));
		int blocks = ((1 << level) + 1 >> 1) + (Run.top(water) - highest << level);
		for (int high = highest; high > low; high--) {
			int light = Run.inWater(water, blocks, atBottom);
			boolean isRest = light == atBottom;
			show(column, isRest ? low : high - 1, high, light, false, true, place);
			if (isRest) {
				return;
			}
			blocks += 1 << level;
		}
	}

	/**
	 * Adds what a column shows between two heights. Never higher up than the last time.
	 *
	 * @param isOpen whether it can be seen from the column in front
	 */
	private void show(int column, int from, int to, int light, boolean alsoClear, boolean isOpen, int place) {
		if (from >= to) {
			return;
		}
		own.lower(to - 1);
		if (isOpen) {
			for (var ahead : front) {
				ahead.lower(to);
			}
		}
		for (int i = own.next(); i < own.end(); i++) {
			long run = own.run(i);
			if (Run.top(run) <= from) {
				return;
			}
			int low = Math.max(from, Run.bottom(run));
			int high = Math.min(to, Run.top(run));
			if (low < high && (alsoClear || !Run.isClear(run))) {
				boolean isDarkened = isOpen && !Run.isClear(run);
				int shade = level == 0 ? 0 : Math.max(isDarkened ? shade(low, high) : 0, Run.shade(run));
				int look = look(run, column, shade, 0);
				stand(Run.isClear(run) ? clearRow : solidRow, low, high, light, look, place, isDarkened && hasEdges);
			}
		}
	}

	/**
	 * Adds the solid cells between two heights, which one only sees by a pixel or two. One look is enough for all that touch each other.
	 */
	private void closeCracks(int column, int from, int to, int light, int place) {
		if (from >= to) {
			return;
		}
		own.lower(to - 1);
		int look = 0;
		int high = 0;
		int low = 0;
		for (int i = own.next(); i < own.end() && Run.top(own.run(i)) > from; i++) {
			long run = own.run(i);
			if (Run.isClear(run)) {
				continue;
			}
			int top = Math.min(to, Run.top(run));
			if (top < low || high == 0) {
				stand(solidRow, low, high, light, look, place, false);
				high = top;
				look = look(run, column, level == 0 ? 0 : Run.shade(run), 0);
			}
			low = Math.max(from, Run.bottom(run));
		}
		stand(solidRow, low, high, light, look, place, false);
	}

	/** @param hasEdges whether it also has to end where one of the columns in front of its neighbours does */
	private void stand(LongArrayList row, int low, int high, int light, int look, int place, boolean hasEdges) {
		for (int from = low, end; from < high; from = end) {
			end = Math.min(high, (from / longest + 1) * longest);
			int edges = 0;
			if (hasEdges) {
				int left = front[1].solidUntil(from);
				int right = front[2].solidUntil(from);
				end = Math.min(end, Math.min(Math.abs(left), Math.abs(right)));
				edges = Edges.of(left > 0, right > 0, front[0].solidUntil(from - 1) > 0, front[0].solidUntil(end) > 0,
						front[1].solidUntil(from - 1) > 0, front[2].solidUntil(from - 1) > 0, front[1].solidUntil(end) > 0,
						front[2].solidUntil(end) > 0);
			}
			row.add(face(from, end, light, look, place) | edges);
		}
	}

	private void plants(Columns all, int side, int sheet) {
		this.side = side;
		for (int row = 0; row < all.side; row++) {
			solidRow.clear();
			for (int place = 0; place < all.side; place++) {
				int column = side == FarFaces.SOUTH ? row * all.side + place : place * all.side + row;
				for (int i = all.first(column); i < all.end(column); i++) {
					long plant = all.run(i);
					if ((looks.sheets(plant) & sheet) != 0) {
						int look = look(looks.plantColor(plant, column), looks.plantTexture(plant), PLANT, 0);
						stand(solidRow, Run.bottom(plant), Run.top(plant), Run.light(plant), look, place, false);
					}
				}
			}
			write(solidRow, plants, row);
		}
	}

	/** @return how much the blocks in front of a side darken its corners, on average. See docs/proof/horizon.md, 5 */
	private int shade(int low, int high) {
		int dark = 2 * (front[0].solidCells(low - 1, low) + front[0].solidCells(high, high + 1));
		for (int i = 1; i < front.length; i++) {
			dark += 2 * front[i].solidCells(low, high) + front[i].solidCells(low - 1, high - 1) + front[i].solidCells(low + 1, high + 1);
		}
		return Math.min(Run.MOST_SHADE, Math.round(Run.MOST_SHADE * dark / (12F * scale * (high - low))));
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

	/**
	 * Like {@link #edgeFloor} inside of the tile, for the side of a chunk or of one of the {@link Parts}.
	 *
	 * @param column the first one along that side
	 * @param before from there to the one in front of it
	 * @param step from there to the next one
	 */
	private int borderFloor(int column, int before, int step) {
		int lowest = SKY;
		for (int own = column; own < column + longest * step; own += step) {
			lowest = Math.min(lowest, Math.min(caves.lowestOpening(tile, own, level), caves.lowestOpening(tile, own + before, level)));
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
			add(to, all[i], place(all[i]), low(all[i]), row, length, high(all[i]) - low(all[i]), edges(all, i, length));
			i += length;
		}
	}

	// Faces as numbers

	/** @return how many places in a row look like the one at i */
	private int alike(long[] faces, int i, int size) {
		// Behind the last place of the tile, one more is the first place with the next look
		int most = Math.min(size - i, tile.side - place(faces[i]));
		int length = 1;
		while (length < most && faces[i + length] >>> Edges.BITS == (faces[i] >>> Edges.BITS) + length
				&& (place(faces[i]) + length) % longest != 0 && Edges.goOn(edges(faces[i + length - 1]), edges(faces[i + length]))) {
			length++;
		}
		return length;
	}

	/** @return those of so many faces together */
	private static int edges(long[] faces, int i, int length) {
		return Edges.beside(edges(faces[i]), edges(faces[i + length - 1]));
	}

	private static int edges(long face) {
		return (int) face & Edges.ALL;
	}

	private static long face(int low, int high, int light, int look, int place) {
		return (long) high << HIGH | (long) low << LOW | (long) light << LIGHT | (long) look << LOOK | (long) place << Edges.BITS;
	}

	private static int place(long face) {
		return (int) face >>> Edges.BITS & (1 << PLACE_BITS) - 1;
	}

	private static int low(long face) {
		return (int) (face >>> LOW) & (1 << HEIGHT_BITS) - 1;
	}

	private static int high(long face) {
		return (int) (face >>> HIGH) & (1 << HEIGHT_BITS) - 1;
	}

	/** @return a number for the color, the texture and the material of a run on this side, and how far below its cell the face is */
	private int look(long run, int column, int shade, int drop) {
		return look(looks.color(run, column, side, shade), looks.texture(run, side), looks.material(run, side), drop);
	}

	private int look(int color, int texture, int material, int drop) {
		long look = (long) drop << DROP | Integer.toUnsignedLong(color) << 24 | (long) texture << 8 | material;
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
	private void add(FarFaces to, long face, int place, int height, int row, int along, int across, int edges) {
		long look = known.getLong((int) (face >>> LOOK) & (1 << LOOK_BITS) - 1);
		boolean isAlongX = side <= FarFaces.SOUTH;
		int behind = side == FarFaces.SOUTH || side == FarFaces.EAST ? row + 1 : row;
		int drop = (int) (look >>> DROP) * Run.dropStep(level);
		to.add(side, scale * (isAlongX ? place : behind), scale * height - drop, scale * (isAlongX ? behind : place), scale * along,
				scale * across,
				(int) (face >>> LIGHT) & 0xFF, (int) look & 0xFF, (int) (look >> 24), (int) (look >> 8) & 0xFFFF, edges);
	}
}
