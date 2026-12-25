package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.helpers.Cloth.Air;
import de.raindancer118.damascium.helpers.Cloth.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ClothTest {
	private static final float SPRINT = 5.6F;
	private static final float BACK = 2.5F / 16;

	private static Cloth run(double seconds, double pictures, float speed) {
		var cloth = new Cloth();
		for (int i = 0; i <= seconds * pictures; i++) {
			double time = i / pictures;
			cloth.moveOn(time * 20, 0, 0, -speed * time, back(), Air.STILL);
		}
		return cloth;
	}

	/** Upside down, but not mirrored: x and y are turned around, z stays. */
	private static Side[] back() {
		var back = new Side().box(5, 0, 12, 2.5F);
		back.place.scale(-1, -1, 1);
		return new Side[] {back};
	}

	private static double angle(float[] places, int from, int to) {
		int column = Cloth.COLUMNS / 2;
		int a = 3 * (from * Cloth.COLUMNS + column);
		int b = 3 * (to * Cloth.COLUMNS + column);
		return Math.toDegrees(Math.atan2(places[b + 2] - places[a + 2], places[a + 1] - places[b + 1]));
	}

	@Test
	void hangsDownWhenNothingMoves() {
		var places = run(4, 60, 0).places();
		assertEquals(0, angle(places, 0, Cloth.ROWS - 1), 8);
		int last = 3 * (Cloth.POINTS - 1 - Cloth.COLUMNS / 2);
		assertEquals(-Cloth.LENGTH, places[last + 1], 0.08);
	}

	@Test
	void staysBehindTheBack() {
		for (float speed : new float[] {-SPRINT, 0, SPRINT, 20}) {
			var places = run(3, 60, speed).places();
			for (int at = 2; at < places.length; at += 3) {
				assertTrue(places[at] > BACK - 0.01, "at " + speed + " blocks per second: " + places[at]);
			}
		}
	}

	/** Just a little, it is meant to hang and not to wave about. */
	@Test
	void liftsALittleWhenItsWearerRuns() {
		double whole = angle(run(4, 60, SPRINT).places(), 0, Cloth.ROWS - 1);
		assertTrue(whole > 6 && whole < 20, "lifted by " + whole);
		double flying = angle(run(4, 60, 20).places(), 0, Cloth.ROWS - 1);
		assertTrue(flying > whole && flying < 32, "lifted by " + flying + " in flight");
	}

	/** Neither while running nor while flying. */
	@ParameterizedTest
	@ValueSource(floats = {4.3F, SPRINT, 20})
	void keepsCalm(float speed) {
		var cloth = new Cloth();
		double least = 180;
		double most = 0;
		for (int i = 0; i < 480; i++) {
			double time = i / 60.0;
			cloth.moveOn(time * 20, 0, 0, -speed * time, back(), Air.STILL);
			if (time > 3) {
				double lifted = angle(cloth.places(), 0, Cloth.ROWS - 1);
				least = Math.min(least, lifted);
				most = Math.max(most, lifted);
			}
		}
		assertTrue(most - least < 5, "swings between " + least + " and " + most);
	}

	@Test
	void neverStretches() {
		for (float speed : new float[] {0, SPRINT, 30}) {
			var places = run(3, 60, speed).places();
			for (int row = 1; row < Cloth.ROWS; row++) {
				for (int column = 0; column < Cloth.COLUMNS; column++) {
					int a = 3 * ((row - 1) * Cloth.COLUMNS + column);
					int b = a + 3 * Cloth.COLUMNS;
					double length = distance(places, a / 3, b / 3);
					assertEquals(Cloth.LENGTH / (Cloth.ROWS - 1), length, 0.02, "row " + row + " at " + speed);
				}
			}
		}
	}

	/** Whoever starts to sprint and turns with it used to drag a rolled up sausage behind, and in flight the corners turned over. */
	@ParameterizedTest
	@CsvSource({"5.6, 0.1, -50", "5.6, 0.1, 0", "5.6, 0.1, 25", "5.6, 0.1, 50", "5.6, 0.1, 180", "22, 0.8, -50", "22, 0.8, 0",
		"22, 0.8, 50"})
	void neverRollsUp(float speed, double secondsToGetThere, float turn) {
		var cloth = new Cloth();
		double z = 0;
		for (int i = 0; i < 360; i++) {
			double time = i / 60.0;
			z -= speed / 60 * Math.clamp((time - 1) / secondsToGetThere, 0, 1) * Math.clamp((4 - time) / 0.2, 0, 1);
			var sides = back();
			double turned = Math.toRadians(turn) * Math.clamp((time - 1) / 0.25, 0, 1);
			sides[0].place.identity().rotateY((float) turned).scale(-1, -1, 1);
			cloth.moveOn(time * 20, 0, 0, z, sides, Air.STILL);
			var places = cloth.places();
			for (int at = Cloth.COLUMNS; at < Cloth.POINTS; at++) {
				int column = at % Cloth.COLUMNS;
				assertTrue(places[3 * at + 1] - places[1] < 0.1, "flies over the head after " + time);
				if (column == Cloth.COLUMNS - 1) {
					assertTrue(distance(places, at - column, at) > 0.75 * Cloth.WIDTH, "rolls up after " + time);
				} else if (column > 0) {
					assertTrue(bend(places, at) < 100, "turns a corner over after " + time + ": " + bend(places, at));
				}
			}
			assertTrue(aside(places, turned) < 0.3, "swings to one side after " + time + ": " + aside(places, turned));
		}
	}

	/** By how many degrees it bends at a point, seen along the cloth. */
	private static double bend(float[] places, int at) {
		double dot = 0;
		for (int i = 0; i < 3; i++) {
			dot += (places[3 * at + i] - places[3 * at - 3 + i]) * (places[3 * at + 3 + i] - places[3 * at + i]);
		}
		return Math.toDegrees(Math.acos(Math.clamp(dot / distance(places, at - 1, at) / distance(places, at, at + 1), -1, 1)));
	}

	private static double distance(float[] places, int from, int to) {
		int a = 3 * from;
		int b = 3 * to;
		return Math.sqrt(Math.pow(places[a] - places[b], 2) + Math.pow(places[a + 1] - places[b + 1], 2)
				+ Math.pow(places[a + 2] - places[b + 2], 2));
	}

	/** How far the lower edge has swung to one side, as a part of the length. */
	private static double aside(float[] places, double turned) {
		int above = 3 * (Cloth.COLUMNS / 2);
		int below = 3 * (Cloth.POINTS - 1 - Cloth.COLUMNS / 2);
		double x = places[below] - places[above];
		double z = places[below + 2] - places[above + 2];
		return Math.abs(x * Math.cos(turned) - z * Math.sin(turned)) / Cloth.LENGTH;
	}

	/** Neither a slow nor a fast computer changes how it falls. */
	@Test
	void looksTheSameAtAnyRate() {
		var slow = run(3, 30, SPRINT).places();
		var fast = run(3, 300, SPRINT).places();
		for (int i = 0; i < slow.length; i++) {
			assertEquals(slow[i], fast[i], 0.06, "number " + i);
		}
	}

	/** Teleports, turns within one tick and long breaks. */
	@Test
	void survivesEverything() {
		var cloth = new Cloth();
		double time = 0;
		for (int i = 0; i < 2000; i++) {
			time += i % 97 == 0 ? 50 : 0.37;
			var side = new Side().box(5, 0, 12, 2.5F);
			side.place.rotateY(i % 13 * 2.1F).rotateX(i % 7 * 0.9F).scale(-1, -1, 1);
			cloth.moveOn(time, i % 31 * 3, i % 17 * 2, i % 101 * 40, new Side[] {side}, new Air(i % 5, 0, 3, i % 50 > 40));
			for (float place : cloth.places()) {
				assertTrue(Math.abs(place) < 2.5, "picture " + i + ": " + place);
			}
		}
	}
}
