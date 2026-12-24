package de.raindancer118.damascium.engine;

import java.util.ArrayDeque;
import java.util.function.IntPredicate;

/**
 * Columns that only lack a diagonal neighbour. The server never sends some of those at the edge of the view, and Minecraft builds
 * without them. Most arrive a moment later though, and waiting for them saves building twice. See docs/PROOF.md, lemma 13.
 */
final class BorderColumns {
	interface Opener {
		void open(int x, int z);
	}

	private record Edge(int x, int z, long since) {
	}

	private static final long PATIENCE_NANOS = 2_000_000_000;

	private final ArrayDeque<Edge> waiting = new ArrayDeque<>();

	/** @param isThere for the column itself and its eight neighbours, by row */
	static boolean isBuildable(IntPredicate isThere) {
		return isThere.test(4) && isThere.test(1) && isThere.test(3) && isThere.test(5) && isThere.test(7);
	}

	static boolean isComplete(IntPredicate isThere) {
		return isBuildable(isThere) && isThere.test(0) && isThere.test(2) && isThere.test(6) && isThere.test(8);
	}

	void add(int x, int z, long now) {
		waiting.add(new Edge(x, z, now));
	}

	/** Opens the ones that have waited long enough. */
	void open(long now, Opener opener) {
		while (!waiting.isEmpty() && now - waiting.peek().since >= PATIENCE_NANOS) {
			var edge = waiting.poll();
			opener.open(edge.x, edge.z);
		}
	}

	boolean isEmpty() {
		return waiting.isEmpty();
	}
}
