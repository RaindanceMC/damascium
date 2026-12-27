package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.regex.Pattern;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector4d;
import org.junit.jupiter.api.Test;

/** The proof is in docs/PROOF.md, lemma 51. */
class GrazingTest {
	private static final int WIDTH = 1920;
	private static final int HEIGHT = 1080;
	private static final float SNAP = 1 / 256F;

	private final Random random = new Random(51);

	/** @return the corner in pixels as the graphics card rounds it, or null if it is not in the picture */
	private static double[] onScreen(Matrix4d viewProjection, Vector3d corner) {
		var clip = viewProjection.transform(new Vector4d(corner, 1));
		if (clip.w < 0.05 || Math.abs(clip.x) > clip.w || Math.abs(clip.y) > clip.w) {
			return null;
		}
		return new double[] {Math.rint((clip.x / clip.w + 1) * WIDTH / 2 / SNAP) * SNAP,
			Math.rint((clip.y / clip.w + 1) * HEIGHT / 2 / SNAP) * SNAP};
	}

	/** Whether the graphics card takes this one for a front, which goes around to the left. */
	private static boolean isFront(double[] a, double[] b, double[] c) {
		return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]) > 0;
	}

	@Test
	void whatLooksLikeAFrontIsNoFartherBehindThanAllowed() {
		int fronts = 0;
		double farthest = 0;
		for (int i = 0; i < 2_000_000; i++) {
			var projection = new Matrix4d().setPerspective(0.6 + 1.3 * random.nextDouble(), WIDTH / (double) HEIGHT, 0.05, 1E5);
			var viewProjection = projection.rotateX(random.nextDouble() - 0.5, new Matrix4d()).rotateY(random.nextDouble() * 7);
			double away = Math.exp(random.nextDouble() * 6 + 2);
			int along = 1 << random.nextInt(5);
			int across = 1 << random.nextInt(5);
			// It looks east and begins behind the eye, which is in the middle
			double angle = random.nextBoolean() ? 0 : Math.PI;
			var low = new Vector3d(0, away * (random.nextDouble() - 0.5), Math.cos(angle) * away);
			double allowed = CameraPrecision.grazing(SNAP, HEIGHT, (float) projection.m11()) * (1.0 / along + 1.0 / across);
			double most = Math.max(Math.abs(low.z), Math.abs(low.z + along));
			double high = Math.max(Math.abs(low.y), Math.abs(low.y + across));
			low.x = 2 * random.nextDouble() * allowed * (most * most + high * high);
			allowed *= low.x * low.x + most * most + high * high;
			var corners = new double[][] {onScreen(viewProjection, low), onScreen(viewProjection, new Vector3d(low).add(0, across, 0)),
				onScreen(viewProjection, new Vector3d(low).add(0, across, along)),
				onScreen(viewProjection, new Vector3d(low).add(0, 0, along))};
			if (corners[0] == null || corners[1] == null || corners[2] == null || corners[3] == null) {
				continue;
			}
			if (isFront(corners[0], corners[1], corners[2]) || isFront(corners[2], corners[3], corners[0])) {
				fronts++;
				farthest = Math.max(farthest, low.x / allowed);
				assertTrue(low.x < allowed, low + " is " + along + " by " + across);
			}
		}
		assertTrue(fronts > 1000 && farthest > 0.3, fronts + " fronts, up to " + farthest);
	}

	/**
	 * For whole sides of a section one number has to do in every view. No picture shows if it is too small, that is one pixel in a hundred
	 * of them.
	 */
	@Test
	void theNumberForSectionsIsEnoughForSmallPictures() {
		var number = Pattern.compile("const float GRAZING = (\\S+);").matcher(ShaderTexts.read("cull.csh"));
		assertTrue(number.find());
		assertEquals(SectionsInView.GRAZING, Float.parseFloat(number.group(1)));
		// Faces of one block with the usual field of view
		float needed = 2 * CameraPrecision.grazing(SNAP, 500, (float) (1 / Math.tan(Math.toRadians(35))));
		assertTrue(SectionsInView.GRAZING >= needed, needed + " blocks");
	}
}
