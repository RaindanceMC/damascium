package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Lemma 28 of docs/PROOF.md: a corner that two sections share is in the same place for both, to the last bit. */
class SeamsTest {
	private static final int STEPS = 2048;

	private static float place(int origin, int camera, float corner, float offset) {
		return (float) (origin - camera) + corner - offset;
	}

	@Test
	void sectionsAgreeOnTheCornersTheyShare() {
		var random = new Random(28);
		for (int i = 0; i < 2_000_000; i++) {
			int origin = 16 * (random.nextInt(480) - 240), camera = random.nextInt(320) - 160;
			float offset = random.nextFloat();
			// Up to 8 blocks beyond the section, like the format allows
			int corner = random.nextInt(33 * STEPS) - 8 * STEPS, other = corner - 16 * STEPS;
			if (other < -8 * STEPS) {
				continue;
			}
			float here = (float) corner / STEPS, there = (float) other / STEPS;
			assertEquals(origin - camera + (double) here, (float) (origin - camera) + here, "the first sum has to be exact");
			assertEquals(Float.floatToRawIntBits(place(origin, camera, here, offset)), Float.floatToRawIntBits(place(origin + 16, camera, there, offset)));
		}
	}

	@Test
	void theShadersAddInThatOrder() throws IOException {
		assertTrue(shader("terrain.vsh").contains("precise vec3 pos = vec3(origin - CameraBlock) + inSection - CameraOffset;"));
		assertTrue(shader("pack.glsl").contains("- damascium_CameraBlock) + here - damascium_CameraOffset;"));
	}

	private static String shader(String name) throws IOException {
		try (var in = SeamsTest.class.getResourceAsStream("/assets/damascium/shaders/" + name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
