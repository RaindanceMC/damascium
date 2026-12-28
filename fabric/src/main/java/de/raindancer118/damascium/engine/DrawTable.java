package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * What the processor has to know about each section to write draws for it: its place, its box, and where its quads are for each layer and
 * side. All of it goes by the {@link SectionIds id} of the section and lies in plain arrays, because it is read for every section in every
 * frame.
 */
final class DrawTable {
	/** Offsets into the numbers of a section. X is the first of three for where it begins, in blocks. */
	private static final int X = 0;
	private static final int LOW = 3;
	private static final int HIGH = 4;
	private static final int SLOT = 5;
	/** {@link Quads#SIDES} bits for each opaque layer, set where a side has no quads. */
	private static final int EMPTY = 6;
	private static final int LEAKS = 7;
	/** Two sections fill a cache line. */
	private static final int NUMBERS = 8;
	/** One for each of the {@link Mesh#GROUPS} and one behind the last. */
	private static final int STARTS = Mesh.GROUPS + 1;
	/** Set in the lower corner of a box that reaches out of its section. */
	private static final int LEANS_OUT = 1 << 24;

	private int[] numbers = {};
	/** The first quad of each group. */
	private int[] starts = {};

	/**
	 * @param x in blocks, like y and z
	 * @param low and high as in {@link Mesh}
	 * @param base its first quad
	 * @param counts per group of quads
	 * @param leaks see {@link Mesh#leaks}
	 */
	void describe(int id, int slot, int x, int y, int z, int low, int high, int base, int[] counts, int leaks) {
		int at = id * NUMBERS;
		if (at >= numbers.length) {
			int ids = id + id / 2 + 256;
			numbers = Arrays.copyOf(numbers, ids * NUMBERS);
			starts = Arrays.copyOf(starts, ids * STARTS);
		}
		numbers[at + X] = x;
		numbers[at + X + 1] = y;
		numbers[at + X + 2] = z;
		numbers[at + LOW] = low | (leansOut(low, high) ? LEANS_OUT : 0);
		numbers[at + HIGH] = high;
		numbers[at + SLOT] = slot;
		int empty = 0;
		int first = base;
		for (int group = 0; group < Mesh.GROUPS; group++) {
			starts[id * STARTS + group] = first;
			first += (char) counts[group];
			empty |= group < Mesh.TRANSLUCENT && counts[group] == 0 ? 1 << group : 0;
		}
		starts[id * STARTS + Mesh.GROUPS] = first;
		numbers[at + EMPTY] = empty;
		numbers[at + LEAKS] = leaks;
	}

	/** @return whether a box reaches out of its section, see {@link Mesh#low} */
	static boolean leansOut(int low, int high) {
		return (low & 0xFF) < 32 || (low >> 8 & 0xFF) < 32 || (low >> 16 & 0xFF) < 32 || (high & 0xFF) > 96 || (high >> 8 & 0xFF) > 96
				|| (high >> 16 & 0xFF) > 96;
	}

	/** From now on it has no quads. */
	void forget(int id) {
		Arrays.fill(starts, id * STARTS, (id + 1) * STARTS, 0);
	}

	int slot(int id) {
		return numbers[id * NUMBERS + SLOT];
	}

	int x(int id) {
		return numbers[id * NUMBERS + X];
	}

	int y(int id) {
		return numbers[id * NUMBERS + X + 1];
	}

	int z(int id) {
		return numbers[id * NUMBERS + X + 2];
	}

	int low(int id) {
		return numbers[id * NUMBERS + LOW];
	}

	int high(int id) {
		return numbers[id * NUMBERS + HIGH];
	}

	boolean leansOut(int id) {
		return (low(id) & LEANS_OUT) != 0;
	}

	/** @return one bit for each side that has no quads in an opaque layer, see {@link Quads#SIDES} */
	int emptySides(int id, int layer) {
		return numbers[id * NUMBERS + EMPTY] >> layer * Quads.SIDES & (1 << Quads.SIDES) - 1;
	}

	/** @return see {@link Mesh#leaks} */
	int leaks(int id) {
		return numbers[id * NUMBERS + LEAKS];
	}

	/** @return where the quads of a section begin in {@link #start}, for one layer */
	static int groups(int id, int layer) {
		return id * STARTS + (layer < Layer.OPAQUE ? layer * Quads.SIDES : Mesh.TRANSLUCENT + layer - Layer.TRANSLUCENT);
	}

	/** @return the first quad of a group, which is also the end of the one before */
	int start(int group) {
		return starts[group];
	}
}
