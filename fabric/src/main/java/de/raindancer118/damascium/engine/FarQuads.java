package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The faces of Distant Horizons in less than a third of their size. It sends four corners with 16 bytes each. Nearly all of its faces are
 * rectangles along the grid, though, so one corner and the size say everything. The few others stay whole. What is close together in the
 * world also ends up close together in memory, so whole blocks of faces can be hidden at once. See docs/proof/far.md, 1 and 2.
 */
final class FarQuads {
	/** Of an entry, a plain face is one and a whole one is four. */
	static final int WORDS = 5;
	static final int BYTES = 4 * WORDS;
	/** What is known about {@link Quads#BLOCK} entries together: the corners of their box, the section, and one bit for each side. */
	static final int BLOCK_BYTES = 16;
	/** Instead of a side: the first of four entries that hold a corner each. */
	static final int WHOLE = 6;
	/** The other three, and gaps. */
	static final int REST = 7;
	/**
	 * For each side one byte per corner. The lowest bit says at which end of the first axis it is (x, but z for west and east), the next
	 * one is for the second axis (y, but z for down and up), and the others are the push to the side.
	 */
	static final int[] CORNERS = {corners(0x31, 1, 0x11, 3, 0x13, 2, 0x33, 0), corners(0x33, 0, 0x13, 2, 0x11, 3, 0x31, 1),
		corners(0x0F, 0, 0x07, 2, 0x05, 3, 0x0D, 1), corners(0x0D, 1, 0x05, 3, 0x07, 2, 0x0F, 0),
		corners(0x3C, 0, 0x1C, 1, 0x14, 3, 0x34, 2), corners(0x34, 2, 0x14, 3, 0x1C, 1, 0x3C, 0)};

	private static final int SIDES = 6;
	/** Of a corner and of a face, as they come in. */
	private static final int CORNER_BYTES = 16;
	static final int QUAD_BYTES = 4 * CORNER_BYTES;
	private static final int MATERIALS = 32;

	/** Steps along each axis of the curve that everything is sorted by. */
	private static final int CURVE_BITS = 7;
	private static final int[] SPREAD = spread();
	private static final int DIGIT = 8;
	private static final int DIGITS = 3;

	/** Four for each face, or null if they come as {@link FarFaces}. */
	private ByteBuffer corners;
	private int[] known;
	private ByteBuffer entries = direct(0);
	private ByteBuffer blocks = direct(0);

	/** Of each face the side, and in front of it for {@link #sort} the place on the curve. */
	private int[] keys = {};
	private int[] order = {};
	private int[] otherOrder = {};

	/** Entries so far. */
	private int count;

	// The block that is being filled: one bit for each side in it, and the box around its faces

	private int sides;
	private int lowX;
	private int lowY;
	private int lowZ;
	private int highX;
	private int highY;
	private int highZ;

	private static int corners(int... pushesAndEnds) {
		int all = 0;
		for (int i = 0; i < 4; i++) {
			all |= (pushesAndEnds[2 * i] << 2 | pushesAndEnds[2 * i + 1]) << 8 * i;
		}
		return all;
	}

	/** @return numbers with two empty bits behind each of their own */
	private static int[] spread() {
		int[] all = new int[1 << CURVE_BITS];
		for (int i = 0; i < all.length; i++) {
			for (int bit = 0; bit < CURVE_BITS; bit++) {
				all[i] |= (i >> bit & 1) << 3 * bit;
			}
		}
		return all;
	}

	private static ByteBuffer direct(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}

	/** @return what the last {@link #pack} has written */
	ByteBuffer entries() {
		return entries;
	}

	/** @return the same for the blocks */
	ByteBuffer blocks() {
		return blocks;
	}

	/**
	 * Faces that let through what is behind them stay in their order.
	 * @param data four corners per face
	 * @return how many entries there are, whole blocks
	 */
	int pack(ByteBuffer data, int quads) {
		corners = data.slice().order(ByteOrder.nativeOrder());
		makeRoom(quads);
		int whole = 0;
		int all = 0;
		boolean blends = false;
		for (int quad = 0; quad < quads; quad++) {
			int side = side(quad * QUAD_BYTES);
			keys[quad] = side;
			order[quad] = quad;
			whole += side == WHOLE ? 1 : 0;
			long place = corners.getLong(quad * QUAD_BYTES);
			all |= (int) (place | place >>> 16 | place >>> 32) & 0xFFFF;
			blends |= corners.get(quad * QUAD_BYTES + 11) != -1;
		}
		return write(quads, whole, all, blends);
	}

	/** The same for faces that are entries already, with their texture and their edges instead of the second color. */
	int pack(FarFaces faces) {
		known = faces.entries();
		int quads = faces.count();
		makeRoom(quads);
		int all = 0;
		boolean blends = false;
		for (int quad = 0; quad < quads; quad++) {
			int at = quad * WORDS;
			keys[quad] = known[at + 2] >>> 29;
			order[quad] = quad;
			all |= known[at] | known[at] >>> 16 | known[at + 1];
			blends |= known[at + 3] >>> 24 != 0xFF;
		}
		return write(quads, 0, all & 0xFFFF, blends);
	}

	private void makeRoom(int quads) {
		if (keys.length < quads) {
			keys = new int[quads + quads / 4];
			order = new int[keys.length];
			otherOrder = new int[keys.length];
		}
	}

	/** @param all the bits of all places */
	private int write(int quads, int whole, int all, boolean blends) {
		if (!blends) {
			sort(quads, Math.max(0, Integer.SIZE - Integer.numberOfLeadingZeros(all) - CURVE_BITS));
		}
		// No whole one reaches from one block into the next, so there may be up to three gaps in front of it
		int most = Quads.whole(quads + 6 * whole);
		entries = room(entries, most * BYTES);
		blocks = room(blocks, most / Quads.BLOCK * BLOCK_BYTES);
		write(quads);
		corners = null;
		known = null;
		return count;
	}

	/** Writes into all of these blocks which section they belong to. Before that it is nobody's. */
	static void belongTo(int section, ByteBuffer blocks) {
		for (int at = blocks.position() + 12; at < blocks.limit(); at += BLOCK_BYTES) {
			blocks.putInt(at, blocks.getInt(at) | section);
		}
	}

	private static ByteBuffer room(ByteBuffer buffer, int bytes) {
		return buffer.capacity() < bytes ? direct(bytes + bytes / 4) : buffer.clear();
	}

	/** @return the side of the face if it is plain, or {@link #WHOLE} */
	private int side(int at) {
		long look = corners.getLong(at + 8) >>> 32;
		int side = (int) (look >>> 8) & 0xFF;
		if (side >= SIDES || (look & 0xFF) >= MATERIALS) {
			return WHOLE;
		}
		int ends = CORNERS[side];
		int lowest = at + CORNER_BYTES * cornerAt(ends, 0);
		int highest = at + CORNER_BYTES * cornerAt(ends, 3);
		long low = corners.getLong(lowest);
		long high = corners.getLong(highest);
		int first = firstAxis(side);
		int second = secondAxis(side);
		int width = number(high, first) - number(low, first);
		int height = number(high, second) - number(low, second);
		if ((width | height) < 0) {
			return WHOLE;
		}
		long place = low & 0xFFFFFFFFFFFFFFL;
		long bottom = corners.getLong(lowest + 8) & 0xFFFFFFFFFFFFL;
		long top = side < 2 ? bottom : corners.getLong(highest + 8) & 0xFFFFFFFFFFFFL;
		for (int i = 0; i < 4; i++) {
			int corner = ends >>> 8 * i;
			long expected = place + ((long) (corner & 1) * width << first) + ((long) (corner >> 1 & 1) * height << second)
					| (long) (corner >> 2 & 0x3F) << 56;
			long expectedLook = (corner & 2) == 0 ? bottom : top;
			if (corners.getLong(at + i * CORNER_BYTES) != expected
					|| (corners.getLong(at + i * CORNER_BYTES + 8) & 0xFFFFFFFFFFFFL) != expectedLook) {
				return WHOLE;
			}
		}
		return bottom >>> 32 == top >>> 32 ? side : WHOLE;
	}

	/** @return which of the four corners is at these ends of both axes */
	private static int cornerAt(int corners, int ends) {
		int i = 0;
		while ((corners >>> 8 * i & 3) != ends) {
			i++;
		}
		return i;
	}

	/** @return where the number for the first axis of a face begins in the place of a corner */
	private static int firstAxis(int side) {
		return side < 4 ? 0 : 32;
	}

	private static int secondAxis(int side) {
		return side < 2 ? 32 : 16;
	}

	private static int number(long place, int axis) {
		return (int) (place >>> axis) & 0xFFFF;
	}

	/** @return the numbers for x, y and z of one of its corners, and something above them */
	private long place(int quad) {
		return known == null ? corners.getLong(quad * QUAD_BYTES)
				: Integer.toUnsignedLong(known[quad * WORDS]) | (long) known[quad * WORDS + 1] << 32;
	}

	/** By their side first, then along a curve that fills the section. Those with the same place keep their order. */
	private void sort(int quads, int shift) {
		var counts = new int[DIGITS][1 << DIGIT];
		for (int quad = 0; quad < quads; quad++) {
			long place = place(quad);
			int key = keys[quad] << 3 * CURVE_BITS | SPREAD[number(place, 0) >> shift] | SPREAD[number(place, 16) >> shift] << 1
					| SPREAD[number(place, 32) >> shift] << 2;
			keys[quad] = key;
			for (int digit = 0; digit < DIGITS; digit++) {
				counts[digit][digit(key, digit)]++;
			}
		}
		for (int digit = 0; digit < DIGITS; digit++) {
			int[] starts = counts[digit];
			int start = 0;
			for (int value = 0; value < starts.length; value++) {
				start += starts[value];
				starts[value] = start - starts[value];
			}
			for (int i = 0; i < quads; i++) {
				int quad = order[i];
				otherOrder[starts[digit(keys[quad], digit)]++] = quad;
			}
			int[] sorted = otherOrder;
			otherOrder = order;
			order = sorted;
		}
		for (int quad = 0; quad < quads; quad++) {
			keys[quad] >>>= 3 * CURVE_BITS;
		}
	}

	private static int digit(int key, int digit) {
		return key >>> digit * DIGIT & (1 << DIGIT) - 1;
	}

	private void write(int quads) {
		count = 0;
		sides = 0;
		for (int i = 0; i < quads; i++) {
			if (known != null) {
				writeKnown(order[i] * WORDS);
				continue;
			}
			int at = order[i] * QUAD_BYTES;
			int side = keys[order[i]];
			if (side != WHOLE) {
				writePlain(at, side);
				continue;
			}
			while (count % Quads.BLOCK > Quads.BLOCK - 4) {
				writeGap();
			}
			for (int corner = 0; corner < 4; corner++) {
				long place = corners.getLong(at + corner * CORNER_BYTES);
				long look = corners.getLong(at + corner * CORNER_BYTES + 8);
				cover(place, place, WHOLE);
				write((int) place, (int) (place >>> 32), (corner == 0 ? WHOLE : REST) << 29, (int) look, (int) (look >>> 32));
			}
		}
		while (count % Quads.BLOCK != 0) {
			writeGap();
		}
		entries.limit(count * BYTES);
		blocks.limit(count / Quads.BLOCK * BLOCK_BYTES);
	}

	private void writePlain(int at, int side) {
		int lowest = at + CORNER_BYTES * cornerAt(CORNERS[side], 0);
		int highest = at + CORNER_BYTES * cornerAt(CORNERS[side], 3);
		long low = corners.getLong(lowest);
		long high = corners.getLong(highest);
		int width = number(high, firstAxis(side)) - number(low, firstAxis(side));
		int height = number(high, secondAxis(side)) - number(low, secondAxis(side));
		int light = number(low, 48) & 0xFF;
		int material = corners.get(at + 12);
		cover(low, high, side);
		write((int) low, number(low, 32) | width << 16, height | light << 16 | material << 24 | side << 29, corners.getInt(lowest + 8),
				corners.getInt(highest + 8));
	}

	private void writeKnown(int at) {
		int side = known[at + 2] >>> 29;
		long low = Integer.toUnsignedLong(known[at]) | (known[at + 1] & 0xFFFFL) << 32;
		long size = (known[at + 1] & 0xFFFF0000L) >>> 16 << firstAxis(side) | (known[at + 2] & 0xFFFFL) << secondAxis(side);
		cover(low, low + size, side);
		write(known[at], known[at + 1], known[at + 2], known[at + 3], known[at + 4]);
	}

	private void writeGap() {
		write(0, 0, REST << 29, 0, 0);
	}

	private void write(int first, int second, int third, int fourth, int fifth) {
		int at = count * BYTES;
		entries.putInt(at, first).putInt(at + 4, second).putInt(at + 8, third).putInt(at + 12, fourth).putInt(at + 16, fifth);
		count++;
		if (count % Quads.BLOCK == 0) {
			finishBlock();
		}
	}

	/** Makes the box of the block larger if it has to be. */
	private void cover(long low, long high, int side) {
		if (sides == 0) {
			lowX = lowY = lowZ = 0xFFFF;
			highX = highY = highZ = 0;
		}
		sides |= 1 << side;
		lowX = Math.min(lowX, number(low, 0));
		lowY = Math.min(lowY, number(low, 16));
		lowZ = Math.min(lowZ, number(low, 32));
		highX = Math.max(highX, number(high, 0));
		highY = Math.max(highY, number(high, 16));
		highZ = Math.max(highZ, number(high, 32));
	}

	private void finishBlock() {
		int at = (count / Quads.BLOCK - 1) * BLOCK_BYTES;
		blocks.putInt(at, lowX | lowY << 16).putInt(at + 4, lowZ | highX << 16).putInt(at + 8, highY | highZ << 16)
				.putInt(at + 12, sides << 24);
		sides = 0;
	}
}
