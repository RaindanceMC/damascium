package de.raindancer118.damascium.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Buffers with something for each quad, and an {@link Arena} that says whose quads are where. If the graphics card can do that, they only
 * have memory for what is in use and a bit more. See docs/PROOF.md, lemma 30.
 */
final class QuadMemory {
	/** @param bytes for each quad */
	private record Share(Buffer buffer, int bytes) {}

	private final Arena arena;
	private final int most;
	private final IntConsumer afterGrowing;
	private final List<Share> shares = new ArrayList<>();
	private int bytesPerQuad;

	/**
	 * @param wanted how many quads there will probably be
	 * @param most how many there can ever be
	 * @param afterGrowing gets the capacity after the buffers have changed. Whatever else there is for each quad has to follow
	 */
	QuadMemory(float wanted, int most, IntConsumer afterGrowing) {
		this.most = most;
		this.afterGrowing = afterGrowing;
		arena = Arena.of(wanted, Buffer.canGrow(), most);
	}

	/** @return a new buffer with so many bytes for each quad */
	Buffer share(int bytes) {
		var buffer = Buffer.large((long) arena.capacity() * bytes, (long) most * bytes);
		shares.add(new Share(buffer, bytes));
		bytesPerQuad += bytes;
		return buffer;
	}

	/** @return the first of so many quads in a row that nobody has, or -1 if there is no room left */
	int take(int quads) {
		int first = arena.take(quads);
		if (first < 0) {
			grow(quads);
			first = arena.take(quads);
		}
		if (first >= 0 && arena.isVacant(first, quads)) {
			if (!VideoMemory.hasRoom(bytes())) {
				arena.give(first, quads);
				return -1;
			}
			arena.settle(first, quads, this::occupy);
		}
		return first;
	}

	private void occupy(int first, int quads) {
		boolean isElsewhere = false;
		for (var share : shares) {
			isElsewhere |= share.buffer.occupy((long) first * share.bytes, (long) quads * share.bytes);
		}
		if (isElsewhere) {
			afterGrowing.accept(arena.capacity());
		}
	}

	void give(int first, int quads) {
		arena.give(first, quads);
	}

	/** @return whether there is much memory between the quads that {@link #tidy} could not give back */
	boolean hasGaps() {
		return growsInPlace() && arena.isSparse();
	}

	/**
	 * Copies quads into a gap, if there is one before them that is large enough. Where they were they still have to be given back.
	 * @return where they are now, or -1 if they stay
	 */
	int moveBack(int first, int quads) {
		int to = arena.takeBefore(first, quads);
		if (to >= 0) {
			shares.forEach(
					share -> share.buffer.copyWithin((long) first * share.bytes, (long) to * share.bytes, (long) quads * share.bytes));
		}
		return to;
	}

	private void grow(int quads) {
		if (VideoMemory.hasRoom(bytes())) {
			int capacity = Arena.grown(arena.capacity(), quads, growsInPlace(), most);
			shares.forEach(share -> share.buffer.ensure((long) capacity * share.bytes, true));
			if (shares.stream().allMatch(share -> share.buffer.size() >= (long) capacity * share.bytes)) {
				arena.grow(capacity);
			}
			afterGrowing.accept(arena.capacity());
		}
	}

	/** Gives back memory once much of it is empty. */
	void tidy() {
		if (growsInPlace()) {
			arena.shrink(arena.enough());
			shares.forEach(share -> share.buffer.shrink((long) arena.capacity() * share.bytes));
			arena.vacate((from, count) -> shares
					.forEach(share -> share.buffer.vacate((long) from * share.bytes, (long) count * share.bytes)));
		}
	}

	private boolean growsInPlace() {
		return shares.getFirst().buffer.growsInPlace();
	}

	/** @return how many quads there are addresses for */
	int capacity() {
		return arena.capacity();
	}

	int used() {
		return arena.used();
	}

	private long bytes() {
		return (long) (arena.capacity() - arena.vacant()) * bytesPerQuad;
	}

	/** @return how many bytes of the buffers have no memory */
	long emptyBytes() {
		return (long) arena.vacant() * bytesPerQuad;
	}
}
