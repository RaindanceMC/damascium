package de.raindancer118.damascium.ground;

import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/** A {@link NormalNoise} that is fast for several values in the same column, with the same bits. Theorem 8 of docs/proof/ground.md. */
final class ColumnNoise {
	/** By how much the second half of the noise is finer than the first one. Minecraft has it in a private constant. */
	private static final double SECOND_SCALE = 1.0181268882175227;

	private final NormalNoise noise;
	private final ColumnOctave[] first;
	private final ColumnOctave[] second;
	/** The bits of the last column, because −0 and 0 are different ones. */
	private long lastX;
	private long lastZ;
	private boolean hasLast;
	/** Whether the octaves stand at the last column. */
	private boolean isColumnReady;

	ColumnNoise(NormalNoise noise) {
		this.noise = noise;
		first = octaves(noise.first);
		second = octaves(noise.second);
	}

	/** @return null for octaves that do not exist */
	private static ColumnOctave[] octaves(PerlinNoise noise) {
		var octaves = new ColumnOctave[noise.noiseLevels.length];
		for (int i = 0; i < octaves.length; i++) {
			octaves[i] = noise.noiseLevels[i] == null ? null : new ColumnOctave(noise.noiseLevels[i]);
		}
		return octaves;
	}

	/** @return the same as {@link NormalNoise#getValue} */
	double valueAt(double x, double y, double z) {
		long bitsX = Double.doubleToRawLongBits(x);
		long bitsZ = Double.doubleToRawLongBits(z);
		if (!hasLast || bitsX != lastX || bitsZ != lastZ) {
			lastX = bitsX;
			lastZ = bitsZ;
			hasLast = true;
			isColumnReady = false;
			// Maybe nobody asks for a second value in this column, so it is not worth preparing yet
			return noise.getValue(x, y, z);
		}
		if (!isColumnReady) {
			setColumn(noise.first, first, x, z);
			setColumn(noise.second, second, x * SECOND_SCALE, z * SECOND_SCALE);
			isColumnReady = true;
		}
		return (sum(noise.first, first, y) + sum(noise.second, second, y * SECOND_SCALE)) * noise.valueFactor;
	}

	private static void setColumn(PerlinNoise noise, ColumnOctave[] octaves, double x, double z) {
		double scale = noise.lowestFreqInputFactor;
		for (var octave : octaves) {
			if (octave != null) {
				octave.setColumn(PerlinNoise.wrap(x * scale), PerlinNoise.wrap(z * scale));
			}
			scale *= 2;
		}
	}

	private static double sum(PerlinNoise noise, ColumnOctave[] octaves, double y) {
		double sum = 0;
		double scale = noise.lowestFreqInputFactor;
		double weight = noise.lowestFreqValueFactor;
		for (int i = 0; i < octaves.length; i++) {
			if (octaves[i] != null) {
				sum += noise.amplitudes.getDouble(i) * octaves[i].valueAt(PerlinNoise.wrap(y * scale), 0, 0) * weight;
			}
			scale *= 2;
			weight /= 2;
		}
		return sum;
	}
}
