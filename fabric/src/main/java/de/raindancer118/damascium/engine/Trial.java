package de.raindancer118.damascium.engine;

import java.util.Arrays;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Picks between two ways to the same picture. Which one is faster depends on the graphics card, the shader pack and the place. So now and
 * then a frame is timed, and once the time does not fit any more a few frames take turns. Only frames right next to each other can be
 * compared, while a world is still being built every one takes longer than the last.
 */
final class Trial {
	/** This many frames of each way are enough for a median. */
	private static final int SAMPLES = 5;
	/** Every so many frames one is timed while nothing is in question. */
	private static final int CHECK_INTERVAL = 8;
	/**
	 * After so many frames the question comes up again, whatever the times say. Drivers often need a while until a new shader is as fast as
	 * it gets, so twice as many each time the answer stays.
	 */
	private static final int FIRST_INTERVAL = 60;
	static final int LONGEST_INTERVAL = 600;
	/** What the slower way costs while asking may be this part of the time in between. */
	private static final int COST_SHARE = 32;
	/** Somebody who looks elsewhere sees other terrain. The question comes up earlier then, but costs a quarter of that. */
	private static final float COS_ELSEWHERE = (float) Math.cos(Math.toRadians(10));
	private static final int TURNED_FACTOR = 4;
	/** After so many frames an answer is lost. */
	private static final int LOST_AFTER = 8;

	private final long[][] times = new long[2][SAMPLES];
	private final int[] counts = new int[2];
	/** The faster way, true for the second one. */
	private boolean best;
	private boolean isAsking = true;
	/** Frames that still take turns. */
	private int turns = 2 * SAMPLES;
	/** What the better way took when it won. */
	private long usual;
	/** Since the last decision. */
	private int frames;
	/** How many it takes at least until the next question, so that asking does not cost more than it saves. */
	private long leastFrames;
	/** After how many the question comes up by itself. */
	private int interval = FIRST_INTERVAL / 2;
	private final Vector3f lookingAt = new Vector3f(0, 0, 1);
	/** Where it was when the better way won. */
	private final Vector3f lookedAt = new Vector3f();

	/** Before {@link #second}, where this frame looks. */
	void look(Matrix4f view) {
		view.getRow(2, lookingAt);
	}

	/** @return whether this frame should go the second way */
	boolean second() {
		return best != (isAsking && turns > 0 && turns % 2 != 0);
	}

	/**
	 * Once per frame, after {@link #second}.
	 * @return whether to find out how long it takes
	 */
	boolean wantsTime() {
		frames++;
		if (!isAsking) {
			return frames % CHECK_INTERVAL == 0;
		}
		boolean timed = turns > 0;
		if (--turns < -LOST_AFTER) {
			turns = 2;
		}
		return timed;
	}

	/** May be told some frames late. */
	void took(boolean second, long nanos) {
		int way = second ? 1 : 0;
		if (counts[way] < SAMPLES) {
			times[way][counts[way]++] = nanos;
		}
		if (isAsking) {
			if (counts[0] == SAMPLES && counts[1] == SAMPLES) {
				decide(median(0), median(1));
			}
		} else if (counts[best ? 1 : 0] == SAMPLES) {
			long now = median(best ? 1 : 0);
			Arrays.fill(counts, 0);
			if (isInDoubt(now)) {
				isAsking = true;
				turns = 2 * SAMPLES;
			}
		}
	}

	private boolean isInDoubt(long now) {
		boolean isDifferent = frames >= interval || Math.abs(now - usual) > usual / 4;
		boolean isTurned = lookingAt.dot(lookedAt) < COS_ELSEWHERE;
		return frames >= leastFrames && isDifferent || frames >= TURNED_FACTOR * leastFrames && isTurned;
	}

	private void decide(long first, long second) {
		isAsking = false;
		interval = best == second < first ? Math.min(2 * interval, LONGEST_INTERVAL) : FIRST_INTERVAL;
		best = second < first;
		usual = Math.min(first, second);
		lookedAt.set(lookingAt);
		leastFrames = Math.min(LONGEST_INTERVAL, COST_SHARE * SAMPLES * Math.abs(first - second) / Math.max(1, usual));
		frames = 0;
		Arrays.fill(counts, 0);
	}

	private long median(int way) {
		Arrays.sort(times[way]);
		return times[way][SAMPLES / 2];
	}
}
