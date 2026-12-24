package de.raindancer118.damascium.ground;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/** One octave of a noise for places above each other. See docs/proof/ground.md, theorem 8. */
final class ColumnOctave {
	private final ImprovedNoise noise;
	private final byte[] table;
	private int cellZ;
	/** What the table has for this cell along x and for the next one. */
	private int near;
	private int far;
	private double x;
	private double z;
	private double weightX;
	private double weightZ;
	private int cellY;
	private boolean hasCell;
	/** The part along x and the one along z of each corner, and what the height is multiplied with. */
	private final double[] alongX = new double[8];
	private final double[] alongZ = new double[8];
	private final double[] rises = new double[8];

	ColumnOctave(ImprovedNoise noise) {
		this.noise = noise;
		table = noise.p;
	}

	void moveTo(double x, double z) {
		double placeX = x + noise.xo;
		double placeZ = z + noise.zo;
		int cellX = Mth.floor(placeX);
		cellZ = Mth.floor(placeZ);
		near = look(cellX);
		far = look(cellX + 1);
		this.x = placeX - cellX;
		this.z = placeZ - cellZ;
		weightX = Mth.smoothstep(this.x);
		weightZ = Mth.smoothstep(this.z);
		hasCell = false;
	}

	/**
	 * @param step heights are rounded down to multiples of it, or 0
	 * @param limit but not by more than this, unless it is negative
	 */
	double at(double y, double step, double limit) {
		double placeY = y + noise.yo;
		int cell = Mth.floor(placeY);
		if (!hasCell || cell != cellY) {
			look(cell, cellZ);
			cellY = cell;
			hasCell = true;
		}
		double inside = placeY - cell;
		double lower = inside;
		if (step != 0) {
			lower = inside - Mth.floor((limit >= 0 && limit < inside ? limit : inside) / step + 1.0E-7F) * step;
		}
		double upper = lower - 1;
		return Mth.lerp3(weightX, Mth.smoothstep(inside), weightZ,
				alongX[0] + rises[0] * lower + alongZ[0], alongX[1] + rises[1] * lower + alongZ[1],
				alongX[2] + rises[2] * upper + alongZ[2], alongX[3] + rises[3] * upper + alongZ[3],
				alongX[4] + rises[4] * lower + alongZ[4], alongX[5] + rises[5] * lower + alongZ[5],
				alongX[6] + rises[6] * upper + alongZ[6], alongX[7] + rises[7] * upper + alongZ[7]);
	}

	private int look(int index) {
		return table[index & 255] & 255;
	}

	private void look(int cellY, int cellZ) {
		int nearLow = look(near + cellY);
		int farLow = look(far + cellY);
		int nearHigh = look(near + cellY + 1);
		int farHigh = look(far + cellY + 1);
		for (int i = 0; i < 8; i += 4) {
			double way = i == 0 ? z : z - 1;
			point(i, nearLow + cellZ, x, way);
			point(i + 1, farLow + cellZ, x - 1, way);
			point(i + 2, nearHigh + cellZ, x, way);
			point(i + 3, farHigh + cellZ, x - 1, way);
			cellZ++;
		}
	}

	private void point(int corner, int index, double x, double z) {
		var direction = SimplexNoise.GRADIENT[look(index) & 15];
		alongX[corner] = direction[0] * x;
		rises[corner] = direction[1];
		alongZ[corner] = direction[2] * z;
	}
}
