package de.raindancer118.damascium.ground;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * An {@link ImprovedNoise} that keeps everything that does not change within a column. The operations and their order are Minecraft's, so
 * every value has the same bits. Theorem 8 of docs/proof/ground.md.
 */
final class ColumnOctave {
	private final ImprovedNoise noise;
	private final byte[] permutation;

	/** What only depends on the column: its place within the cell, the weights of the interpolation and the first hashes. */
	private double x;
	private double z;
	private double weightX;
	private double weightZ;
	private int cellZ;
	private int hashX;
	private int hashNextX;

	/** What also depends on the height of the cell. */
	private int cellY;
	private boolean isCellReady;
	/** For each of the eight corners the products of its gradient along x and z, and the gradient along y. */
	private final double[] alongX = new double[8];
	private final double[] alongZ = new double[8];
	private final double[] gradientY = new double[8];

	ColumnOctave(ImprovedNoise noise) {
		this.noise = noise;
		permutation = noise.p;
	}

	/** Has to be called before {@link #valueAt}. */
	void setColumn(double x, double z) {
		double shiftedX = x + noise.xo;
		double shiftedZ = z + noise.zo;
		int cellX = Mth.floor(shiftedX);
		cellZ = Mth.floor(shiftedZ);
		hashX = permute(cellX);
		hashNextX = permute(cellX + 1);
		this.x = shiftedX - cellX;
		this.z = shiftedZ - cellZ;
		weightX = Mth.smoothstep(this.x);
		weightZ = Mth.smoothstep(this.z);
		isCellReady = false;
	}

	/**
	 * @param step heights are rounded down to multiples of this, or not at all if it is 0
	 * @param limit but by no more than this, unless it is negative
	 */
	double valueAt(double y, double step, double limit) {
		double shiftedY = y + noise.yo;
		int cell = Mth.floor(shiftedY);
		if (!isCellReady || cell != cellY) {
			setCell(cell);
		}
		double inCell = shiftedY - cell;
		double lower = inCell;
		if (step != 0) {
			lower = inCell - Mth.floor((limit >= 0 && limit < inCell ? limit : inCell) / step + 1.0E-7F) * step;
		}
		double upper = lower - 1;
		return Mth.lerp3(weightX, Mth.smoothstep(inCell), weightZ,
				alongX[0] + gradientY[0] * lower + alongZ[0], alongX[1] + gradientY[1] * lower + alongZ[1],
				alongX[2] + gradientY[2] * upper + alongZ[2], alongX[3] + gradientY[3] * upper + alongZ[3],
				alongX[4] + gradientY[4] * lower + alongZ[4], alongX[5] + gradientY[5] * lower + alongZ[5],
				alongX[6] + gradientY[6] * upper + alongZ[6], alongX[7] + gradientY[7] * upper + alongZ[7]);
	}

	private int permute(int index) {
		return permutation[index & 255] & 255;
	}

	private void setCell(int cellY) {
		int hashLower = permute(hashX + cellY);
		int hashNextLower = permute(hashNextX + cellY);
		int hashUpper = permute(hashX + cellY + 1);
		int hashNextUpper = permute(hashNextX + cellY + 1);
		for (int i = 0; i < 2; i++) {
			int corner = 4 * i;
			int cornerZ = cellZ + i;
			double fromCornerZ = i == 0 ? z : z - 1;
			setCorner(corner, hashLower + cornerZ, x, fromCornerZ);
			setCorner(corner + 1, hashNextLower + cornerZ, x - 1, fromCornerZ);
			setCorner(corner + 2, hashUpper + cornerZ, x, fromCornerZ);
			setCorner(corner + 3, hashNextUpper + cornerZ, x - 1, fromCornerZ);
		}
		this.cellY = cellY;
		isCellReady = true;
	}

	/**
	 * @param x the way from the corner to the column
	 * @param z the same along the other axis
	 */
	private void setCorner(int corner, int hash, double x, double z) {
		var gradient = SimplexNoise.GRADIENT[permute(hash) & 15];
		alongX[corner] = gradient[0] * x;
		gradientY[corner] = gradient[1];
		alongZ[corner] = gradient[2] * z;
	}
}
