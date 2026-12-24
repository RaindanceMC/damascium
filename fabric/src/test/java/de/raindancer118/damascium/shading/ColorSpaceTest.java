package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** docs/proof/shading.md, 11. */
class ColorSpaceTest {
	@ParameterizedTest
	@EnumSource
	void mixesNothingButShares(ColorSpace space) {
		for (var row : space.fromSrgb()) {
			assertEquals(1, row[0] + row[1] + row[2], 1e-12);
			for (double share : row) {
				assertTrue(share > -1e-12, space + " cuts off " + share);
			}
		}
	}

	@Test
	void leavesSrgbAlone() {
		assertMatrix(new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, ColorSpace.SRGB, 1e-12);
	}

	/** As published for daylight white, rounded to four places. */
	@Test
	void agreesWithTheStandards() {
		assertMatrix(new double[][] {{0.8225, 0.1775, 0}, {0.0332, 0.9668, 0}, {0.0171, 0.0724, 0.9105}}, ColorSpace.DISPLAY_P3, 2e-4);
		assertMatrix(new double[][] {{0.6274, 0.3293, 0.0433}, {0.0691, 0.9195, 0.0114}, {0.0164, 0.0880, 0.8956}}, ColorSpace.REC2020,
				2e-4);
		assertMatrix(new double[][] {{0.7152, 0.2848, 0}, {0, 1, 0}, {0, 0.0412, 0.9588}}, ColorSpace.ADOBE_RGB, 2e-4);
	}

	private static void assertMatrix(double[][] expected, ColorSpace space, double tolerance) {
		var rows = space.fromSrgb();
		for (int row = 0; row < 3; row++) {
			assertArrayEquals(expected[row], rows[row], tolerance, space + " row " + row);
		}
	}
}
