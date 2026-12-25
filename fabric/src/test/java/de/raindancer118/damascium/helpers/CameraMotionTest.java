package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class CameraMotionTest {
	private static final double PACE = 10;

	/** Turns for a while and then stops. */
	private static double[] leaning(int pictures) {
		var head = new CameraMotion();
		var seen = new double[20];
		double step = 1.0 / pictures;
		for (int i = 0; i < 2 * pictures; i++) {
			head.lean(i < pictures ? 180 * step : 0, i < pictures ? 0.2 : 0, 1, PACE, step);
			if ((i + 1) % (pictures / 10) == 0) {
				seen[(i + 1) / (pictures / 10) - 1] = head.leaning();
			}
		}
		return seen;
	}

	@Test
	void leaningIsTheSameWithFewAndManyPictures() {
		var few = leaning(30);
		var many = leaning(600);
		for (int i = 0; i < few.length; i++) {
			assertEquals(many[i], few[i], 0.02, "after " + (i + 1) / 10.0 + " s");
		}
		assertTrue(many[9] > 2 && many[9] < 3.6, "leans by " + many[9]);
		assertEquals(0, many[19], 0.02);
	}

	@Test
	void itLeansToTheSideItGoesTo() {
		var head = new CameraMotion();
		head.lean(-20, 0, 1, PACE, 0.1);
		assertTrue(head.leaning() < 0);
		head = new CameraMotion();
		head.lean(0, 0.2, 1, PACE, 0.1);
		assertTrue(head.leaning() > 0);
	}

	@Test
	void withoutItNothingLeans() {
		var head = new CameraMotion();
		for (int i = 0; i < 100; i++) {
			head.lean(30, 0.3, 0, PACE, 0.01);
			assertEquals(0, head.leaning());
		}
	}

	private static double deepest(double speed, int pictures) {
		var head = new CameraMotion();
		head.land(speed, 1);
		double deepest = 0;
		for (int i = 0; i < pictures; i++) {
			head.settle(11, 1.0 / pictures);
			assertTrue(head.lower() >= 0, "swings over");
			deepest = Math.max(deepest, head.lower());
		}
		assertEquals(0, head.lower(), 0.001);
		return deepest;
	}

	@Test
	void aLandingIsDeeperAfterAHigherFall() {
		assertEquals(0, deepest(0.42, 100), "an ordinary jump");
		double low = deepest(0.7, 100);
		double high = deepest(1.4, 100);
		assertTrue(low > 0.02 && high > low && deepest(3.9, 100) < 0.18, low + " " + high);
		assertEquals(high, deepest(1.4, 1000), 0.002);
		assertEquals(0, deepest(60, 100), "a teleport");
	}

	@Test
	void breathComesAfterARestAndGoesAtOnce() {
		var head = new CameraMotion();
		head.breathe(1, 0, 1);
		assertEquals(0, head.lower());
		double low = 0;
		double high = 0;
		for (int i = 0; i < 2000; i++) {
			head.breathe(1, 0, 0.01);
			low = Math.min(low, head.lower());
			high = Math.max(high, head.lower());
		}
		assertTrue(low < -0.015 && high > 0.015 && high < 0.02, low + " " + high);
		for (int i = 0; i < 400; i++) {
			head.breathe(0, 0, 0.01);
		}
		assertEquals(0, head.lower());
	}

	/** As long as nothing moves, the renderer keeps what it knows about the view. */
	@Test
	void mostPicturesOfABreathAreTheSameView() {
		var head = new CameraMotion();
		for (int i = 0; i < 3000; i++) {
			head.breathe(1, 0, 0.002);
		}
		int changes = 0;
		double before = head.lower();
		for (int i = 0; i < 5000; i++) {
			head.breathe(1, 0, 0.002);
			assertEquals(before, head.lower(), 0.001);
			changes += head.lower() == before ? 0 : 1;
			before = head.lower();
		}
		assertTrue(changes > 100 && changes < 250, changes + " in 10 seconds");
	}

	/** The ray through the middle of the picture ends where it did without any motion. */
	@Test
	void theMiddleOfThePictureStaysWhereItIs() {
		for (double pitch = -1.5; pitch <= 1.5; pitch += 0.25) {
			for (double distance : new double[] {0.4, 1, 3, 20, 400}) {
				for (double drop : new double[] {-0.02, 0.01, 0.17}) {
					var view = new Quaterniond().rotationYXZ(0.7, pitch, 0);
					var ahead = view.transform(new Vector3d(0, 0, -1));
					var up = view.transform(new Vector3d(0, 1, 0));
					var target = new Vector3d(ahead).mul(distance).add(0, drop, 0);
					view.rotateX(CameraMotion.raise(drop, 1 / distance, ahead.y, up.y)).rotateZ(-0.04);
					var now = view.transform(new Vector3d(0, 0, -1));
					assertEquals(0, now.angle(target), 1e-6, pitch + " " + distance + " " + drop);
				}
			}
		}
	}

	@Test
	void theViewGlidesOverEdges() {
		var head = new CameraMotion();
		head.look(0.5, 1);
		head.land(1.4, 1);
		head.settle(11, 0.05);
		head.look(0.5, 0.004);
		head.look(0.02, 0.004);
		// Nothing jumps in the first picture, and soon it is exact again
		assertEquals(0.5, head.nearnessNow(), 0.05);
		head.look(0.02, 0.5);
		assertEquals(0.02, head.nearnessNow(), 0.001);
	}
}
