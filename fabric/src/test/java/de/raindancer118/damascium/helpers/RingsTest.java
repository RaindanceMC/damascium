package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RingsTest {
	private static final Vec3 CAMERA = new Vec3(100, 64, -20);

	@BeforeEach
	void calm() {
		Rings.clear();
	}

	private static float[] fill(int matrix, long now) {
		var to = new float[16];
		Rings.fill(matrix, CAMERA, now, 0.5F, to);
		return to;
	}

	private static int count(long now) {
		int count = 0;
		for (int matrix = 0; matrix < Rings.MATRICES; matrix++) {
			var to = fill(matrix, now);
			for (int i = 3; i < 16; i += 4) {
				count += to[i] > 0 ? 1 : 0;
			}
		}
		return count;
	}

	@Test
	void countsFromTheCamera() {
		Rings.add(103, -18, 1000, 0.7F);
		var to = fill(0, 1010);
		assertArrayEquals(new float[] {3, 2, 10.5F / 20, 0.7F}, Arrays.copyOf(to, 4), 1e-5F);
		assertEquals(1, count(1010));
	}

	@Test
	void isGoneAfterAWhile() {
		Rings.add(103, -18, 1000, 0.7F);
		assertEquals(0, count(1000 + 200));
		// Another world may be younger
		assertEquals(0, count(3));
	}

	/** Things bob up and down in the water. */
	@Test
	void doesNotFallInAgainAtOnce() {
		Rings.add(103, -18, 1000, 0.7F);
		Rings.add(103.2, -18, 1004, 0.7F);
		assertEquals(1, count(1005));
		Rings.add(103.2, -18, 1030, 0.7F);
		Rings.add(105, -18, 1031, 0.7F);
		assertEquals(3, count(1032));
	}

	@Test
	void theOldestMakesRoom() {
		for (int i = 0; i < 20; i++) {
			Rings.add(100 + 2 * i, 0, 1000 + i, 0.5F);
		}
		assertEquals(8, count(1020));
	}

	@Test
	void whatFallsFasterMakesHigherWaves() {
		float seed = Rings.strength(new Vec3(0, -0.2, 0), 0.25F);
		float jump = Rings.strength(new Vec3(0, -1.5, 0), 0.6F);
		assertTrue(seed >= 0.4F && jump > seed && jump <= 1.5F);
	}
}
