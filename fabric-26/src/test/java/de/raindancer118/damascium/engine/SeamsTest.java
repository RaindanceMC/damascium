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

	/**
	 * Like terrain.vsh.
	 * @param stored as in the buffer, 8 blocks more than from the origin
	 */
	private static float place(int origin, int camera, int stored, float offset) {
		return (float) ((origin - camera) * STEPS + stored - 8 * STEPS) / STEPS + offset;
	}

	@Test
	void sectionsAgreeOnTheCornersTheyShare() {
		var random = new Random(28);
		for (int i = 0; i < 2_000_000; i++) {
			int origin = 16 * (random.nextInt(480) - 240), camera = random.nextInt(320) - 160;
			// Minecraft hands over what is missing to the camera, so it is never positive
			float offset = -random.nextFloat();
			int stored = 16 * STEPS + random.nextInt(16 * STEPS);
			int steps = (origin - camera) * STEPS + stored - 8 * STEPS;
			assertEquals(steps, (int) (float) steps, "has to be exact");
			assertEquals(Float.floatToRawIntBits(place(origin, camera, stored, offset)),
					Float.floatToRawIntBits(place(origin + 16, camera, stored - 16 * STEPS, offset)));
		}
	}

	@Test
	void theShaderAddsInThatOrder() throws IOException {
		assertTrue(shader()
				.contains("vec3 pos = vec3((Section.xyz - CameraBlockPos) * 2048 + place(corner) - 16384) / 2048.0 + CameraOffset;"));
	}

	private static String shader() throws IOException {
		try (var in = SeamsTest.class.getResourceAsStream("/assets/damascium/shaders/core/terrain.vsh")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
