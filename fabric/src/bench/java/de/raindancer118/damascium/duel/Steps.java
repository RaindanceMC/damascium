package de.raindancer118.damascium.duel;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongPredicate;

/** What is still to do, one step per frame. A step can ask for a pause after it, or put others in front of the next one. */
final class Steps {
	private static final LongPredicate NOTHING = now -> true;

	private static final Deque<Runnable> LEFT = new ArrayDeque<>();
	private static long pauseEnd;
	private static LongPredicate condition = NOTHING;

	private Steps() {}

	static void add(Runnable step) {
		LEFT.add(step);
	}

	static void addFirst(Runnable step) {
		LEFT.addFirst(step);
	}

	static void pause(double seconds) {
		pauseEnd = System.nanoTime() + (long) (seconds * 1e9);
	}

	/** @param condition what has to hold before the next step, asked in every frame after the pause with the time when that ended */
	static void waitUntil(LongPredicate condition) {
		Steps.condition = condition;
	}

	/** @param now when the frame ended */
	static void afterFrame(long now) {
		if (now < pauseEnd || !condition.test(now)) {
			return;
		}
		condition = NOTHING;
		if (!LEFT.isEmpty()) {
			LEFT.poll().run();
		}
	}
}
