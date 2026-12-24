package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TextureStreaksTest {
	private static final int WIDTH = 64;
	private static final int HEIGHT = 256;

	private static boolean[] rain(long seed, int drops) {
		var random = new Random(seed);
		var visible = new boolean[WIDTH * HEIGHT];
		for (int i = 0; i < drops; i++) {
			int x = random.nextInt(WIDTH);
			int y = random.nextInt(HEIGHT);
			for (int length = random.nextInt(9); length >= 0; length--) {
				visible[(y + length) % HEIGHT * WIDTH + x] = true;
			}
		}
		return visible;
	}

	private static int streaksAt(TextureStreaks streaks, float u, float v) {
		int found = 0;
		for (int i = 0; i < streaks.count(); i++) {
			var streak = streaks.streaks()[i];
			if (u >= streak.x && u <= streak.z && v >= streak.y && v <= streak.w) {
				found++;
			}
		}
		return found;
	}

	/** Lemma 35. */
	@Test
	void everyVisibleTexelIsInExactlyOneStreak() {
		var random = new Random(1);
		for (int round = 0; round < 20; round++) {
			var visible = rain(round, 5 + 4 * round);
			var streaks = TextureStreaks.of(visible, WIDTH, HEIGHT);
			assertTrue(streaks.count() <= TextureStreaks.MOST);
			for (int i = 0; i < 20_000; i++) {
				int x = random.nextInt(WIDTH);
				int y = random.nextInt(HEIGHT);
				// Also right on the borders, where rounding could go either way
				float u = (x + (i % 3 == 0 ? random.nextInt(2) : random.nextFloat())) / WIDTH;
				float v = (y + (i % 5 == 0 ? random.nextInt(2) : random.nextFloat())) / HEIGHT;
				int found = streaksAt(streaks, u, v);
				assertTrue(visible[y * WIDTH + x] ? found == 1 : found <= 1, found + " at " + u + " " + v);
			}
		}
	}

	@Test
	void theyLeaveOutMostOfThePicture() {
		var streaks = TextureStreaks.of(rain(7, 60), WIDTH, HEIGHT);
		double area = 0;
		for (int i = 0; i < streaks.count(); i++) {
			var streak = streaks.streaks()[i];
			area += (streak.z - streak.x) * (streak.w - streak.y);
		}
		assertTrue(area < 0.08, "area " + area);
	}

	@Test
	void largerPicturesBecomeCoarser() {
		int scale = 8;
		var small = rain(3, 40);
		var large = new boolean[WIDTH * scale * HEIGHT * scale];
		for (int y = 0; y < HEIGHT * scale; y++) {
			for (int x = 0; x < WIDTH * scale; x++) {
				large[y * WIDTH * scale + x] = small[y / scale * WIDTH + x / scale];
			}
		}
		var expected = TextureStreaks.of(small, WIDTH, HEIGHT);
		var found = TextureStreaks.of(large, WIDTH * scale, HEIGHT * scale);
		assertEquals(expected.count(), found.count());
		for (int i = 0; i < found.count(); i++) {
			// Only the 16th of a texel around them is smaller
			assertEquals(expected.streaks()[i].x, found.streaks()[i].x, 0.07F / WIDTH);
			assertEquals(expected.streaks()[i].w, found.streaks()[i].w, 0.07F / HEIGHT);
		}
	}

	@Test
	void aFullPictureIsNotWorthIt() {
		var full = new boolean[WIDTH * HEIGHT];
		Arrays.fill(full, true);
		assertNull(TextureStreaks.of(full, WIDTH, HEIGHT));
		var chequered = new boolean[WIDTH * HEIGHT];
		for (int i = 0; i < chequered.length; i++) {
			chequered[i] = i % 7 == 0;
		}
		assertNull(TextureStreaks.of(chequered, WIDTH, HEIGHT));
	}

	@Test
	void anEmptyPictureHasNone() {
		assertEquals(0, TextureStreaks.of(new boolean[WIDTH * HEIGHT], WIDTH, HEIGHT).count());
	}

	@Test
	void aSingleTexelInTheCornerStaysInsideThePicture() {
		var visible = new boolean[WIDTH * HEIGHT];
		visible[0] = true;
		var streak = TextureStreaks.of(visible, WIDTH, HEIGHT).streaks()[0];
		assertArrayEquals(new float[] {0, 0, 17 / 16F / WIDTH, 17 / 16F / HEIGHT}, new float[] {streak.x, streak.y, streak.z, streak.w});
	}
}
