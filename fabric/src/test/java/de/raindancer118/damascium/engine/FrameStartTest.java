package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

/** Lemma 36, played through with numbers. */
class FrameStartTest {
	private static final long MS = 1_000_000;
	/** By how much a nap may be too long. */
	private static final double NAP = 0.14;

	private record Result(double frame, double delay) {}

	/**
	 * @param parts how long the card takes from one mark to the next.
	 * @param finer false leaves it at one waiting frame
	 */
	private static Result play(IntToDoubleFunction processor, double[] parts, boolean finer) {
		int frames = 4000;
		double card = 0;
		for (double part : parts) {
			card += part;
		}
		var left = new long[FrameStart.MOST_MARKS];
		double sum = card;
		for (int i = 0; i < parts.length; i++) {
			left[i] = (long) (sum * MS);
			sum -= parts[i];
		}
		var rest = new FrameStart();
		var lateness = new Lateness();
		long begun = System.nanoTime();
		var done = new double[frames];
		double start = 0;
		double delays = 0;
		for (int n = 0; n < frames; n++) {
			double before = n > 0 ? done[n - 1] : 0;
			double handed = start + processor.applyAsDouble(n);
			rest.prepared((long) ((handed - start) * MS));
			lateness.frame(n > 0 && before <= handed, begun + (long) (handed * MS));
			double begins = Math.max(before, handed);
			done[n] = begins + card;
			delays += n >= frames / 2 ? done[n] - start : 0;
			if (n % 32 == 0) {
				rest.measured(left, parts.length);
			}
			int mark = finer && lateness.waiting() == 1 ? rest.mark() : FrameStart.NONE;
			int older = n - lateness.waiting();
			double until = mark != FrameStart.NONE ? done[n] - left[mark] / (double) MS : older >= 0 ? done[older] : 0;
			start = until <= handed ? handed : until + NAP;
		}
		return new Result((done[frames - 1] - done[frames / 2 - 1]) / (frames - frames / 2), delays / (frames - frames / 2));
	}

	/** Complementary: shadow, terrain, light, water, and what comes over the whole screen. */
	private static final double[] PACK = {1.5, 0.3, 3.1, 2.8, 1, 0.3, 2.1, 0.1, 0.4, 0.3, 1, 1.1, 0.4};

	@Test
	void theCardStaysBusyAndTheDelayShrinks() {
		double card = Arrays.stream(PACK).sum();
		for (double processor = 0.5; processor < 8; processor += 0.25) {
			double needs = processor;
			var before = play(n -> needs, PACK, false);
			var after = play(n -> needs, PACK, true);
			assertEquals(card, before.frame, 1e-6);
			assertEquals(card, after.frame, 1e-6, "processor " + processor);
			assertTrue(after.delay <= before.delay + 1e-6);
		}
		assertTrue(play(n -> 1.5, PACK, true).delay < 1.3 * card);
		assertTrue(play(n -> 1.5, PACK, false).delay > 1.95 * card);
	}

	/** Every fourth picture has a tick in it, and now and then chunks arrive. */
	@Test
	void ticksCostNoFrames() {
		var random = new Random(1);
		var extra = random.doubles(4000).map(chance -> chance < 0.01 ? 4 : 0).toArray();
		double card = Arrays.stream(PACK).sum();
		var after = play(n -> 1.4 + (n % 4 == 0 ? 1.2 : 0) + extra[n], PACK, true);
		assertTrue(after.frame < 1.002 * card, "a frame takes " + after.frame + " of " + card);
		assertTrue(after.delay < 1.5 * card, "delay " + after.delay);
	}

	@Test
	void aSlowProcessorNeverWaits() {
		for (double processor = 14.5; processor < 40; processor += 0.5) {
			double needs = processor;
			assertEquals(needs, play(n -> needs, PACK, true).frame, 1e-6);
		}
	}

	/** Below that nobody notices, and each mark is work for the card. */
	@Test
	void shortPicturesAreLeftAlone() {
		var rest = new FrameStart();
		rest.prepared(MS / 10);
		rest.measured(new long[] {3 * MS, 2 * MS, MS}, 3);
		assertEquals(FrameStart.NONE, rest.mark());
	}

	@Test
	void oneHiccupChangesLittle() {
		var rest = new FrameStart();
		for (int i = 0; i < 100; i++) {
			rest.prepared(MS);
		}
		rest.measured(new long[] {14 * MS, 9 * MS, 5 * MS, 2 * MS, MS}, 5);
		assertEquals(3, rest.mark());
		rest.prepared(80 * MS);
		assertEquals(2, rest.mark());
	}

	@Test
	void longerPicturesCountSlowlyShorterOnesAtOnce() {
		var rest = new FrameStart();
		for (int i = 0; i < 100; i++) {
			rest.prepared(MS);
		}
		rest.measured(new long[] {20 * MS, 10 * MS}, 2);
		assertEquals(1, rest.mark());
		rest.measured(new long[] {5 * MS, MS}, 2);
		assertEquals(0, rest.mark());
		rest.measured(new long[] {20 * MS, 2 * MS}, 2);
		assertEquals(0, rest.mark());
	}
}
