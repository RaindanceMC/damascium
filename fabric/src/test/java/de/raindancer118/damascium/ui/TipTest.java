package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TipTest {
	private static final float SHEET = 760;
	private static final float ROW = 44;

	private static Tip.Place place(float width, float height, float row, int bars, int lines) {
		return Tip.place(width, height, SHEET, 232, row, row + ROW, bars, lines);
	}

	@Test
	void standsBesideTheRowIfThereIsRoom() {
		var place = place(1920, 1080, 300, 2, 3);
		assertTrue(place.x() > SHEET);
		assertTrue(place.y() >= 300 && place.y() < 300 + ROW / 2);
		assertEquals(3, place.lines());
	}

	@Test
	void neverLeavesTheWindow() {
		for (float width : new float[] {960, 1100, 1280, 1920}) {
			for (float height : new float[] {540, 720, 1080}) {
				for (float row = 76; row + ROW <= height - 64; row += 7) {
					for (int lines = 0; lines < 60; lines++) {
						int bars = lines == 0 ? 2 : lines % 3;
						var place = place(width, height, row, bars, lines);
						assertTrue(place.lines() >= Math.min(1, lines) && place.lines() <= lines);
						assertTrue(place.x() >= 0 && place.x() + Tip.WIDTH <= width, width + " " + place);
						assertTrue(place.y() >= 0 && place.y() + Tip.height(bars, place.lines()) <= height,
								height + " " + row + " " + place);
					}
				}
			}
		}
	}

	@Test
	void neverHidesItsOwnRow() {
		for (float row = 76; row + ROW <= 540 - 64; row += 7) {
			for (int lines = 0; lines < 60; lines++) {
				int bars = lines == 0 ? 2 : lines % 3;
				var place = place(960, 540, row, bars, lines);
				assertTrue(place.y() >= row + ROW || place.y() + Tip.height(bars, place.lines()) <= row, row + " " + place);
			}
		}
	}
}
