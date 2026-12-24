package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CalmTest {
	private final Calm calm = new Calm(2);

	@Test
	void waitsUntilNothingMoves() {
		calm.next(new float[] {0, 1}, 100);
		assertFalse(calm.wantsOthers(100));
		calm.next(new float[] {0, 1}, 200);
		assertFalse(calm.wantsOthers(99 + Calm.LONG_ENOUGH));
		calm.next(new float[] {0, 2}, 300);
		assertFalse(calm.wantsOthers(100 + Calm.LONG_ENOUGH));
		assertTrue(calm.wantsOthers(300 + Calm.LONG_ENOUGH));
		assertFalse(calm.fits());
		calm.write();
		assertTrue(calm.fits());
		assertFalse(calm.wantsOthers(Long.MAX_VALUE));
	}

	/** Back out of the water the programs from before are still good. */
	@Test
	void theSameNumbersFitAgain() {
		calm.next(new float[] {0, 1}, 0);
		calm.write();
		calm.next(new float[] {1, 1}, 10);
		assertFalse(calm.fits());
		calm.next(new float[] {0, 1}, 20);
		assertTrue(calm.fits());
	}

	/** Whatever happens, the written numbers only count while each of them is the current one, bit by bit. */
	@Test
	void neverFitsOtherNumbers() {
		var random = new Random(13);
		float[] choice = {0, -0F, 1, 0.5F, Float.NaN, 2};
		float[] written = null;
		long time = 0;
		for (int i = 0; i < 100_000; i++) {
			float[] numbers = {choice[random.nextInt(choice.length)], choice[random.nextInt(2)]};
			calm.next(numbers, time += random.nextLong(Calm.LONG_ENOUGH));
			assertEquals(written != null && Arrays.equals(written, numbers), calm.fits());
			if (calm.wantsOthers(time + random.nextLong(2 * Calm.LONG_ENOUGH))) {
				calm.write();
				written = numbers;
			}
		}
	}
}
