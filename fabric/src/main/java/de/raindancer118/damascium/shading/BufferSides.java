package de.raindancer118.damascium.shading;

import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Finds out which of its two textures each buffer is read from, while the programs of a pass are put in a row. True is the second one.
 *
 * <p>The rules are those of Iris (BufferFlipper, CompositeRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class BufferSides {
	private final boolean[] second;
	/** By buffer, whether a program of this pass has changed it. */
	private final boolean[] touched;
	private final IntConsumer needsBoth;

	/**
	 * @param second where the last pass ended, goes on from there
	 * @param needsBoth is told every buffer that really has two textures
	 */
	BufferSides(boolean[] second, IntConsumer needsBoth) {
		this.second = second;
		this.needsBoth = needsBoth;
		touched = new boolean[second.length];
	}

	/** What the pack wants swapped before the first program. */
	void start(Map<Integer, Boolean> flips) {
		flips.forEach((buffer, flip) -> {
			if (flip && buffer < second.length) {
				flip(buffer);
			}
		});
	}

	/** What the next program reads. */
	boolean[] read() {
		return second.clone();
	}

	/** Whether a program of this pass changed a buffer already. */
	boolean[] touched() {
		return touched.clone();
	}

	/** What a program draws into: always the texture that it does not read. */
	boolean[] written(int[] drawBuffers) {
		var written = second.clone();
		for (int buffer : drawBuffers) {
			needsBoth.accept(buffer);
			written[buffer] = !second[buffer];
		}
		return written;
	}

	/**
	 * What a program has drawn is what the next one reads.
	 * @param flips what the pack says itself, that counts more. A buffer that is drawn into and also flipped by hand is swapped twice.
	 */
	void after(int[] drawBuffers, Map<Integer, Boolean> flips) {
		for (int buffer : drawBuffers) {
			if (flips.getOrDefault(buffer, true)) {
				flip(buffer);
				touched[buffer] = true;
			}
		}
		flips.forEach((buffer, flip) -> {
			if (flip && buffer < second.length) {
				flip(buffer);
				touched[buffer] = true;
			}
		});
	}

	private void flip(int buffer) {
		needsBoth.accept(buffer);
		second[buffer] = !second[buffer];
	}
}
