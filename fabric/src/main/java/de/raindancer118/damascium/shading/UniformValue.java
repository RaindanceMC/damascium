package de.raindancer118.damascium.shading;

import java.util.Arrays;

/** A number, a vector or a matrix that shaders ask for by its name. */
final class UniformValue {
	interface Floats {
		void fill(float[] to);
	}

	interface Ints {
		void fill(int[] to);
	}

	/** One of these two is null. */
	final float[] floats;
	final int[] ints;
	/** Whether it may change between two draws of one picture. */
	final boolean perDraw;
	/** Grows whenever the content became another one. */
	int version = 1;
	/** Whether a program uses it, so that it has to follow the game even while that program rests. */
	boolean isWanted;
	private final Floats fillFloats;
	private final Ints fillInts;
	private final float[] nextFloats;
	private final int[] nextInts;
	/** The one that it was last asked for. */
	private int picture = -1;

	private UniformValue(int size, boolean perDraw, Floats fillFloats, Ints fillInts) {
		this.perDraw = perDraw;
		this.fillFloats = fillFloats;
		this.fillInts = fillInts;
		floats = fillFloats == null ? null : new float[size];
		nextFloats = fillFloats == null ? null : new float[size];
		ints = fillInts == null ? null : new int[size];
		nextInts = fillInts == null ? null : new int[size];
	}

	static UniformValue floats(int size, boolean perDraw, Floats fill) {
		return new UniformValue(size, perDraw, fill, null);
	}

	static UniformValue ints(int size, boolean perDraw, Ints fill) {
		return new UniformValue(size, perDraw, null, fill);
	}

	int size() {
		return floats == null ? ints.length : floats.length;
	}

	float number(int index) {
		return floats == null ? ints[index] : floats[index];
	}

	int integer(int index) {
		return ints == null ? (int) floats[index] : ints[index];
	}

	/** @param picture the number of the picture. Within the same one, only values that change per draw are asked for again. */
	void refresh(int picture) {
		if (!perDraw) {
			if (this.picture == picture) {
				return;
			}
			this.picture = picture;
		}
		if (floats != null) {
			fillFloats.fill(nextFloats);
			if (!Arrays.equals(floats, nextFloats)) {
				System.arraycopy(nextFloats, 0, floats, 0, floats.length);
				version++;
			}
		} else {
			fillInts.fill(nextInts);
			if (!Arrays.equals(ints, nextInts)) {
				System.arraycopy(nextInts, 0, ints, 0, ints.length);
				version++;
			}
		}
	}
}
