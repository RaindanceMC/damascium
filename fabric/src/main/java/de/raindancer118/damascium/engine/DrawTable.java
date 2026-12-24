package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * What the processor has to know about each section to write draws for it: its place, its box, and how many quads it has per layer and
 * side. All of it goes by the {@link SectionIds id} of the section and lies in plain arrays, because it is read for every section in every
 * frame.
 */
final class DrawTable {
	/** Offsets into the numbers of a section. X is the first of three for where it begins, in blocks. */
	private static final int X = 0;
	private static final int LOW = 3;
	private static final int HIGH = 4;
	private static final int BASE = 5;
	private static final int SLOT = 6;
	private static final int NUMBERS = 7;
	/** Set in the lower corner of a box that reaches out of its section. */
	private static final int LEANS_OUT = 1 << 24;

	private int[] numbers = {};
	/** Quads per section and group, see {@link Mesh#GROUPS}. */
	private char[] counts = {};
	/** Quads per section and layer, so empty layers cost nothing. */
	private int[] totals = {};

	/**
	 * @param x in blocks, like y and z
	 * @param low and high as in {@link Mesh}
	 * @param base its first quad
	 * @param counts per group of quads
	 */
	void describe(int id, int slot, int x, int y, int z, int low, int high, int base, int[] counts) {
		int at = id * NUMBERS;
		if (at >= numbers.length) {
			grow(id + id / 2 + 256);
		}
		numbers[at + X] = x;
		numbers[at + X + 1] = y;
		numbers[at + X + 2] = z;
		numbers[at + LOW] = low | (leansOut(low, high) ? LEANS_OUT : 0);
		numbers[at + HIGH] = high;
		numbers[at + BASE] = base;
		numbers[at + SLOT] = slot;
		forget(id);
		for (int group = 0; group < Mesh.GROUPS; group++) {
			this.counts[id * Mesh.GROUPS + group] = (char) counts[group];
			totals[id * Layer.COUNT + layer(group)] += (char) counts[group];
		}
	}

	private void grow(int ids) {
		numbers = Arrays.copyOf(numbers, ids * NUMBERS);
		counts = Arrays.copyOf(counts, ids * Mesh.GROUPS);
		totals = Arrays.copyOf(totals, ids * Layer.COUNT);
	}

	private static int layer(int group) {
		return group < Mesh.TRANSLUCENT ? group / Quads.SIDES : group - Mesh.TRANSLUCENT + Layer.TRANSLUCENT;
	}

	/** @return whether a box reaches out of its section, see {@link Mesh#low} */
	static boolean leansOut(int low, int high) {
		return (low & 0xFF) < 32 || (low >> 8 & 0xFF) < 32 || (low >> 16 & 0xFF) < 32 || (high & 0xFF) > 96 || (high >> 8 & 0xFF) > 96
				|| (high >> 16 & 0xFF) > 96;
	}

	/** From now on it has no quads. */
	void forget(int id) {
		Arrays.fill(totals, id * Layer.COUNT, (id + 1) * Layer.COUNT, 0);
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

	/** @return how many quads the section has in a layer */
	int total(int id, int layer) {
		return totals[id * Layer.COUNT + layer];
	}

	/** @return the first quad of the section in a layer */
	int first(int id, int layer) {
		int first = numbers[id * NUMBERS + BASE];
		for (int before = 0; before < layer; before++) {
			first += totals[id * Layer.COUNT + before];
		}
		return first;
	}

	/** @return how many quads of an opaque layer belong to a side, see {@link Quads#SIDES} */
	int count(int id, int layer, int side) {
		return counts[id * Mesh.GROUPS + layer * Quads.SIDES + side];
	}
}
