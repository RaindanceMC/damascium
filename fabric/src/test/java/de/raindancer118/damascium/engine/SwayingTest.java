package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Lemma 1 of docs/proof/atmosphere.md, which is what the culling relies on. */
class SwayingTest {
	private final Random random = new Random(3);

	private double[] phases() {
		return random.doubles(4, 0, 2 * Math.PI).toArray();
	}

	private double place() {
		return random.nextDouble() * 1024;
	}

	@Test
	void nothingGoesFartherThanTheCullingAllows() {
		double bent = 0;
		double trembling = 0;
		for (int i = 0; i < 2_000_000; i++) {
			var phases = phases();
			var top = Swaying.bent(place(), place(), phases);
			var leaf = Swaying.trembling(place(), place(), place(), phases);
			bent = Math.max(bent, Math.hypot(top[0], top[1]));
			trembling = Math.max(trembling, Math.sqrt(leaf[0] * leaf[0] + leaf[1] * leaf[1] + leaf[2] * leaf[2]));
		}
		assertTrue(bent <= Swaying.MOST_BENT && bent > 0.9 * Swaying.MOST_BENT, "plants: " + bent);
		assertTrue(trembling <= Swaying.MOST_TREMBLING && trembling > 0.8 * Swaying.MOST_TREMBLING, "leaves: " + trembling);
	}

	@Test
	void neighboursMoveAlmostTheSameWay() {
		double most = 0;
		for (int i = 0; i < 1_000_000; i++) {
			var phases = phases();
			double x = place();
			double y = place();
			double z = place();
			int axis = random.nextInt(3);
			double step = 1e-3;
			var here = Swaying.trembling(x, y, z, phases);
			var there = Swaying.trembling(x + (axis == 0 ? step : 0), y + (axis == 1 ? step : 0), z + (axis == 2 ? step : 0), phases);
			for (int i2 = 0; i2 < 3; i2++) {
				most = Math.max(most, Math.abs(there[i2] - here[i2]) / step);
			}
		}
		assertTrue(most <= Swaying.STEEPEST_TREMBLING && most > 0.8 * Swaying.STEEPEST_TREMBLING, "" + most);
	}

	/** The waves begin again after 1024 blocks, and a section only knows its place up to that. */
	@Test
	void theLandHasNoSeam() {
		var phases = phases();
		var here = Swaying.trembling(0, 70, 5, phases);
		var there = Swaying.trembling(1024, 70, 5 - 1024, phases);
		for (int i = 0; i < 3; i++) {
			assertEquals(here[i], there[i], 1e-9);
		}
	}

	@Test
	void noFaceTurnsFartherThanTheCullingAllows() {
		for (int i = 0; i < 200_000; i++) {
			float change = random.nextFloat() * 0.3F;
			int axis = random.nextInt(3);
			var before = new Vector3f[4];
			var after = new Vector3f[4];
			float width = 0.1F + random.nextFloat();
			float height = 0.1F + random.nextFloat();
			for (int corner = 0; corner < 4; corner++) {
				float a = corner == 1 || corner == 2 ? width : 0;
				float b = corner >= 2 ? height : 0;
				before[corner] = new Vector3f().setComponent((axis + 1) % 3, a).setComponent((axis + 2) % 3, b);
				after[corner] = new Vector3f(before[corner]);
			}
			// Each edge changes by no more than its length allows
			var alongWidth = change(change * width);
			var alongHeight = change(change * height);
			after[1].add(alongWidth);
			after[2].add(alongWidth).add(alongHeight);
			after[3].add(alongHeight);
			assertTrue(FaceTilt.of(before, after) <= Swaying.tilt(change) + 1e-4, change + " turns by " + FaceTilt.of(before, after));
		}
	}

	private Vector3f change(float most) {
		return new Vector3f(random.nextFloat(-most, most), random.nextFloat(-most, most), random.nextFloat(-most, most));
	}

	@Test
	void theShaderHasTheSameWaves() {
		var text = ShaderTexts.read("sway.glsl");
		for (var wave : new String[] {"vec2(14.0, 9.0)", "vec2(91.0, 67.0)", "vec2(-157.0, 211.0)", "vec3(171.0, 133.0, 97.0)",
			"vec3(-121.0, 189.0, 143.0)", "vec3(109.0, -151.0, 178.0)", "0.7 + 0.3 *", "0.35 + 0.65 * swing", "0.25 * flutter",
			"smoothstep(64.0, 96.0"}) {
			assertTrue(text.contains(wave), wave);
		}
	}
}
