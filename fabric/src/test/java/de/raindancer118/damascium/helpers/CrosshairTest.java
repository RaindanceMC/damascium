package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.helpers.Crosshair.Shape;
import org.junit.jupiter.api.Test;

class CrosshairTest {
	private static String[] picture(Shape shape, int size, int gap, int width, int scale) {
		int side = (2 * Crosshair.reach(shape.ordinal(), size, gap) + 1) * scale;
		var lines = new String[side];
		for (int y = 0; y < side; y++) {
			var line = new StringBuilder();
			for (int x = 0; x < side; x++) {
				float part = Crosshair.coverage(shape, size, gap, width, scale, x + 0.5 - side / 2.0, y + 0.5 - side / 2.0);
				line.append(part == 0 ? '.' : part == 1 ? '#' : '+');
			}
			lines[y] = line.toString();
		}
		return lines;
	}

	/** Four units in each direction, like the picture of Minecraft. */
	@Test
	void theCrossIsLikeThatOfMinecraftAtFirst() {
		var lines = picture(Shape.CROSS, 4, 0, 100, 1);
		assertEquals(9, lines.length);
		for (int i = 0; i < 9; i++) {
			assertEquals(i == 4 ? "#########" : "....#....", lines[i]);
		}
	}

	@Test
	void theGapIsInTheMiddle() {
		assertEquals("###...###", picture(Shape.CROSS, 3, 2, 100, 1)[4]);
		assertEquals("##.##", picture(Shape.CROSS, 2, 1, 100, 1)[2]);
		assertEquals("###.#.###", picture(Shape.CROSS_AND_DOT, 3, 2, 100, 1)[4]);
	}

	@Test
	void nothingIsCutOffAndEverythingIsInTheMiddle() {
		for (var shape : Shape.values()) {
			for (int size = 1; size <= 12; size++) {
				for (int gap = 0; gap <= 8; gap += 2) {
					for (int width : new int[] {50, 100, 150, 200}) {
						for (int scale = 1; scale <= 4; scale++) {
							check(shape, size, gap, width, scale);
						}
					}
				}
			}
		}
	}

	private static void check(Shape shape, int size, int gap, int width, int scale) {
		var what = shape + " " + size + " " + gap + " " + width + " " + scale;
		var lines = picture(shape, size, gap, width, scale);
		int last = lines.length - 1;
		boolean isAnyThere = false;
		for (int i = 0; i <= last; i++) {
			assertEquals(new StringBuilder(lines[i]).reverse().toString(), lines[i], what);
			if (shape != Shape.TEE) {
				assertEquals(lines[last - i], lines[i], what);
			}
			isAnyThere |= !lines[i].equals(".".repeat(last + 1));
		}
		assertEquals(shape != Shape.MINECRAFT, isAnyThere, what);
		if (shape == Shape.DOT || shape == Shape.CIRCLE || shape == Shape.CIRCLE_AND_DOT) {
			assertEquals(".".repeat(last + 1), lines[0], what);
		}
	}

	@Test
	void theTeeHasNothingAboveTheMiddle() {
		var lines = picture(Shape.TEE, 3, 0, 100, 1);
		assertEquals(".......", lines[0]);
		assertEquals("#######", lines[3]);
		assertEquals("...#...", lines[6]);
	}

	/** An even number of pixels around a middle of odd width would lie between two pixels. */
	@Test
	void linesStaySharp() {
		for (int scale = 1; scale <= 6; scale++) {
			int last = 0;
			for (int percent = 50; percent <= 200; percent += 25) {
				int width = Crosshair.lineWidth(percent, scale);
				assertTrue(width > 0 && width % 2 == scale % 2 && width >= last, percent + " at " + scale + " is " + width);
				last = width;
			}
			assertEquals(scale, Crosshair.lineWidth(100, scale));
		}
	}
}
