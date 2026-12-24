package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.InterfacePainter;
import org.joml.Vector4f;

/**
 * What the numbers of a picture mean to the monitor. Packs paint for sRGB, a monitor that takes them for something else shows too much
 * color.
 *
 * <p>Same order as the macros a pack gets for them. Where the numbers come from is in docs/proof/shading.md, 11.
 */
enum ColorSpace {
	SRGB(0.64, 0.33, 0.30, 0.60, 0.15, 0.06, 0),
	DCI_P3(0.68, 0.32, 0.265, 0.69, 0.15, 0.06, 2.6),
	DISPLAY_P3(0.68, 0.32, 0.265, 0.69, 0.15, 0.06, 0),
	REC2020(0.708, 0.292, 0.17, 0.797, 0.131, 0.046, 2.4),
	ADOBE_RGB(0.64, 0.33, 0.21, 0.71, 0.15, 0.06, 563 / 256.0);

	/** Daylight, the white of sRGB. */
	private static final double WHITE_X = 0.3127;
	private static final double WHITE_Y = 0.329;

	/** From light in these colors to the light that an eye sees. */
	private final double[][] toEye;
	/** The power that the monitor raises its numbers to, 0 for the curve of sRGB. */
	private final double curve;
	/** What {@link #apply} hands to the graphics card, null until then. */
	private Vector4f[] rows;

	/**
	 * The three colors that a monitor mixes all others from, as places in the CIE diagram.
	 * @param curve see {@link #curve}
	 */
	ColorSpace(double redX, double redY, double greenX, double greenY, double blueX, double blueY, double curve) {
		this.curve = curve;
		double[][] primaries = {eye(redX, redY), eye(greenX, greenY), eye(blueX, blueY)};
		var matrix = new double[3][3];
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				matrix[row][column] = primaries[column][row];
			}
		}
		// The same white for all of them, so white stays white
		var shares = times(inverse(matrix), eye(WHITE_X, WHITE_Y));
		for (var row : matrix) {
			for (int column = 0; column < 3; column++) {
				row[column] *= shares[column];
			}
		}
		toEye = matrix;
	}

	/** @return x, y and z of a color with brightness 1 */
	private static double[] eye(double x, double y) {
		return new double[] {x / y, 1, (1 - x - y) / y};
	}

	/** @return rows that turn light of sRGB into light of this one */
	double[][] fromSrgb() {
		var back = inverse(toEye);
		var result = new double[3][3];
		for (int column = 0; column < 3; column++) {
			var light = times(back, new double[] {SRGB.toEye[0][column], SRGB.toEye[1][column], SRGB.toEye[2][column]});
			for (int row = 0; row < 3; row++) {
				result[row][column] = light[row];
			}
		}
		return result;
	}

	private static double[] times(double[][] rows, double[] vector) {
		var result = new double[3];
		for (int row = 0; row < 3; row++) {
			result[row] = rows[row][0] * vector[0] + rows[row][1] * vector[1] + rows[row][2] * vector[2];
		}
		return result;
	}

	/** By the rule of Cramer. */
	private static double[][] inverse(double[][] of) {
		var result = new double[3][3];
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				int nextRow = (column + 1) % 3;
				int lastRow = (column + 2) % 3;
				int nextColumn = (row + 1) % 3;
				int lastColumn = (row + 2) % 3;
				result[row][column] = of[nextRow][nextColumn] * of[lastRow][lastColumn] - of[nextRow][lastColumn] * of[lastRow][nextColumn];
			}
		}
		double determinant = result[0][0] * of[0][0] + result[0][1] * of[1][0] + result[0][2] * of[2][0];
		for (var row : result) {
			for (int column = 0; column < 3; column++) {
				row[column] /= determinant;
			}
		}
		return result;
	}

	/** The one that the player has chosen. */
	static ColorSpace current() {
		return values()[Settings.get().colorSpace];
	}

	/** @param picture the texture that is also being drawn into */
	void apply(int picture) {
		if (this == SRGB) {
			return;
		}
		if (rows == null) {
			var exact = fromSrgb();
			rows = new Vector4f[3];
			for (int row = 0; row < 3; row++) {
				rows[row] = new Vector4f((float) exact[row][0], (float) exact[row][1], (float) exact[row][2], 0);
			}
		}
		InterfacePainter.recolor(picture, rows, (float) curve);
	}
}
