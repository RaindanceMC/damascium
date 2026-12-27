package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/**
 * What quads have in common. Most of them are one of a few thousand shapes in one of a few thousand colours, so on the graphics card a quad
 * is four numbers: which shape in which block, how bright its corners are, how much light they get and which colour. The light of white
 * ones may be any. See docs/PROOF.md, lemma 46. For all threads.
 *
 * <p>The first number of each quad, its head, lies apart from the other three, because it is all that the test for hidden quads reads.
 *
 * <p>A shape is a quad in the first block of a section, laid out like {@link Quads#corner}, without light and colour. The few quads that do
 * not fit have a shape of their own that says everything.
 */
final class QuadShapes {
	/** Numbers per quad. */
	static final int INTS = 4;
	static final int HEAD_BYTES = Integer.BYTES;
	/** What is left of a quad without its head. */
	static final int REST_BYTES = Integer.BYTES * (INTS - 1);
	/** How many shapes a quad can name next to its light and colour. In the head this number stands for all from here on. */
	static final int MOST = (1 << 19) - 1;
	/** The light has all its bits, and the colour is white. */
	private static final int FINE = 1 << 31;
	/** Instead of a colour: the shape has it, and everything else as well. Its number is the second one. */
	static final int WHOLE = 0xFFFF;
	private static final int PAGE = 1 << 12;
	private static final int PLACE = 0xFFFF;
	/** From here on a corner might pass the end of its numbers in another block. */
	private static final int FARTHEST = PLACE - (15 << 11);
	private static final int WHITE = 0xFFFFFF;
	/** Light is a multiple of four, except where Minecraft weighs it for a face that does not fill its side of the block. */
	private static final int FINE_LIGHT = 0x03030000;

	/** Numbers that are the same for some quads, and which one that is. Only ever gets more. */
	private static final class Table {
		private final int length;
		private final int most;
		private volatile int[][] pages = new int[0][];
		/** One more than the number, or 0. Twice as long as needed at least. */
		private volatile int[] places = new int[1 << 12];
		private volatile int count;

		Table(int length, int most) {
			this.length = length;
			this.most = most;
		}

		/** @return which one these numbers are, or -1 if there are too many */
		int find(int[] numbers, int hash) {
			int found = look(numbers, hash);
			return found >= 0 ? found : add(numbers, hash);
		}

		/** Somebody may be adding meanwhile. What is not whole yet does not count, and nothing is ever replaced. */
		private int look(int[] numbers, int hash) {
			int count = this.count;
			int[][] pages = this.pages;
			int[] places = this.places;
			for (int at = hash & places.length - 1;; at = at + 1 & places.length - 1) {
				int found = places[at] - 1;
				if (found < 0) {
					return -1;
				}
				if (found < count && isAt(pages[found / PAGE], found % PAGE * length, numbers)) {
					return found;
				}
			}
		}

		private boolean isAt(int[] page, int at, int[] numbers) {
			for (int i = 0; i < length; i++) {
				if (page[at + i] != numbers[i]) {
					return false;
				}
			}
			return true;
		}

		private synchronized int add(int[] numbers, int hash) {
			int found = look(numbers, hash);
			if (found >= 0) {
				return found;
			}
			int next = count;
			if (next == most) {
				return -1;
			}
			if (next % PAGE == 0) {
				int[][] more = Arrays.copyOf(pages, pages.length + 1);
				more[next / PAGE] = new int[PAGE * length];
				pages = more;
			}
			System.arraycopy(numbers, 0, pages[next / PAGE], next % PAGE * length, length);
			if (2 * next >= places.length) {
				spread();
			}
			put(places, hash, next);
			count = next + 1;
			return next;
		}

		private void spread() {
			var larger = new int[2 * places.length];
			int[] numbers = new int[length];
			for (int i = 0; i < count; i++) {
				copy(i, numbers);
				put(larger, hash(numbers, length), i);
			}
			places = larger;
		}

		private static void put(int[] places, int hash, int number) {
			int at = hash & places.length - 1;
			while (places[at] != 0) {
				at = at + 1 & places.length - 1;
			}
			places[at] = number + 1;
		}

		void copy(int from, int to, Copy copy) {
			while (from < to) {
				int end = Math.min(to, (from / PAGE + 1) * PAGE);
				copy.put(pages[from / PAGE], from % PAGE * length, (end - from) * length, from * length);
				from = end;
			}
		}

		void copy(int number, int[] to) {
			System.arraycopy(pages[number / PAGE], number % PAGE * length, to, 0, length);
		}
	}

	private final Table shapes = new Table(Quads.INTS, Integer.MAX_VALUE);
	private final Table colors = new Table(1, WHOLE);

	/** For one thread. */
	static final class Room {
		private final int[] shape = new int[Quads.INTS];
		private final int[] color = new int[1];
		private int[] quads = {};
	}

	QuadShapes() {
		// Number 0, which the shader knows
		colors.find(new int[] {WHITE}, hash(new int[] {WHITE}, 1));
	}

	/** Frees what it gets. The heads come first. */
	ByteBuffer pack(ByteBuffer quads, Room room) {
		int numbers = quads.remaining() / Integer.BYTES;
		if (room.quads.length < numbers) {
			room.quads = new int[numbers + numbers / 2];
		}
		quads.asIntBuffer().get(room.quads, 0, numbers);
		MemoryUtil.memFree(quads);
		int[] packed = pack(room.quads, numbers / Quads.INTS, room);
		var copy = MemoryUtil.memAlloc(packed.length * Integer.BYTES);
		copy.asIntBuffer().put(packed);
		return copy;
	}

	/**
	 * @param quads as {@link Quads#corner} writes them.
	 * @return a head for each, then three more numbers for each
	 */
	int[] pack(int[] quads, int count, Room room) {
		int[] packed = new int[count * INTS];
		for (int i = 0; i < count; i++) {
			packed[i] = pack(quads, i * Quads.INTS, packed, count + i * (INTS - 1), room);
		}
		return packed;
	}

	/** @return the head */
	private int pack(int[] from, int at, int[] to, int out, Room room) {
		int cell = cell(from, at);
		int color = isEven(from, at) ? color(from[at + 2] & WHITE, room) : WHOLE;
		boolean isFine = ((from[at + 1] | from[at + 5] | from[at + 9] | from[at + 13]) & FINE_LIGHT) != 0;
		int shape = color == WHOLE || isFine && color != 0 ? MOST : shape(from, at, cell, false, room);
		if (shape >= MOST) {
			to[out] = shape(from, at, cell, true, room);
			to[out + 1] = 0;
			to[out + 2] = WHOLE << 16;
			return Math.min(to[out], MOST) << 12 | cell;
		}
		// Two sides in one have no brightness at the corners, and that of the first one stands for both
		to[out] = QuadPairs.isPair(from, at) ? from[at + 6]
				: from[at + 2] >>> 24 | from[at + 6] >>> 24 << 8 | from[at + 10] >>> 24 << 16 | from[at + 14] >>> 24 << 24;
		if (isFine) {
			to[out + 1] = from[at + 1] >>> 16 | from[at + 5] & ~PLACE;
			to[out + 2] = from[at + 9] >>> 16 | from[at + 13] & ~PLACE;
			return FINE | shape << 12 | cell;
		}
		int fourth = light(from[at + 13]);
		to[out + 1] = light(from[at + 1]) | light(from[at + 5]) << 12 | fourth << 24;
		to[out + 2] = light(from[at + 9]) | fourth >> 8 << 12 | color << 16;
		return shape << 12 | cell;
	}

	/** @param isWhole with its light and colours */
	private int shape(int[] from, int at, int cell, boolean isWhole, Room room) {
		int[] shape = room.shape;
		for (int i = 0; i < Quads.INTS; i += Quads.CORNER_INTS) {
			int xy = from[at + i];
			int z = from[at + i + 1];
			shape[i] = (xy & PLACE) - ((cell & 15) << 11) & PLACE | (xy >>> 16) - ((cell >> 4 & 15) << 11) << 16;
			shape[i + 1] = (z & PLACE) - (cell >> 8 << 11) & PLACE | (isWhole ? z & ~PLACE : 0);
			shape[i + 2] = isWhole ? from[at + i + 2] : 0;
			shape[i + 3] = from[at + i + 3];
		}
		return shapes.find(shape, hash(shape, Quads.INTS));
	}

	/** @return the block in the middle of the quad, four bits per axis */
	private static int cell(int[] from, int at) {
		int x = 0;
		int y = 0;
		int z = 0;
		for (int i = at; i < at + Quads.INTS; i += Quads.CORNER_INTS) {
			x += from[i] & PLACE;
			y += from[i] >>> 16;
			z += from[i + 1] & PLACE;
		}
		return cell(x) | cell(y) << 4 | cell(z) << 8;
	}

	private static int cell(int sum) {
		return Math.clamp((sum >> 13) - 8, 0, 15);
	}

	private static int light(int number) {
		return number >>> 18 & 0x3F | number >>> 26 << 6;
	}

	/** Whether all corners have the same colour. */
	private static boolean isEven(int[] from, int at) {
		if (QuadPairs.isPair(from, at)) {
			return from[at + 10] == 0 && from[at + 14] == 0 && from[at + 6] >>> 8 == 0;
		}
		int color = from[at + 2];
		int differences = color ^ from[at + 6] | color ^ from[at + 10] | color ^ from[at + 14];
		// With light at the first corner alone it would look like two sides in one
		return (differences & WHITE) == 0 && (color >>> 24 == 0 || (from[at + 6] | from[at + 10] | from[at + 14]) >>> 24 != 0);
	}

	/**
	 * The box of a shape in the first block, like {@link Quads#low} and {@link Quads#high}. In another block it moves along, 32 steps for
	 * each. See docs/PROOF.md, lemma 48.
	 *
	 * @param to gets two numbers. The first one is negative if the box may be anywhere, and it is empty if nothing can be seen of the quad
	 */
	static void box(int[] shapes, int at, int[] to, int out) {
		int first = shapes[at + 1] & PLACE;
		boolean isPoint = true;
		boolean isFar = false;
		for (int i = at; i < at + Quads.INTS; i += Quads.CORNER_INTS) {
			int z = shapes[i + 1] & PLACE;
			isPoint &= shapes[i] == shapes[at] && z == first;
			isFar |= Math.max(z, Math.max(shapes[i] & PLACE, shapes[i] >>> 16)) > FARTHEST;
		}
		to[out] = isPoint ? 1 : isFar ? 1 << 31 : Quads.low(shapes, at);
		to[out + 1] = isPoint ? 0 : isFar ? (1 << 30) - 1 : Quads.high(shapes, at);
	}

	private int color(int color, Room room) {
		room.color[0] = color;
		int number = colors.find(room.color, hash(room.color, 1));
		return number < 0 ? WHOLE : number;
	}

	/** Somebody who keeps a copy of all numbers. */
	interface Copy {
		/** @param at where the first of them belongs among all */
		void put(int[] numbers, int first, int length, int at);
	}

	int shapes() {
		return shapes.count;
	}

	int colors() {
		return colors.count;
	}

	/** Copies all shapes from one number up to another. */
	void copyShapes(int from, int to, Copy copy) {
		shapes.copy(from, to, copy);
	}

	/** The same for the colours. */
	void copyColors(int from, int to, Copy copy) {
		colors.copy(from, to, copy);
	}

	private static int hash(int[] numbers, int length) {
		long hash = 0;
		for (int i = 0; i < length; i++) {
			hash = (hash ^ numbers[i]) * 0x9E3779B97F4A7C15L;
			hash ^= hash >>> 32;
		}
		return (int) (hash ^ hash >>> 17);
	}
}
