package de.raindancer118.damascium.ground;

import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/** A whole noise for places above each other. See docs/proof/ground.md, theorem 8. */
final class ColumnNoise {
	private static final double SECOND = 1.0181268882175227;

	private final NormalNoise noise;
	private final ColumnOctave[] first;
	private final ColumnOctave[] second;
	private long lastX;
	private long lastZ;
	private boolean hasLast;
	private boolean isColumn;

	ColumnNoise(NormalNoise noise) {
		this.noise = noise;
		first = of(noise.first);
		second = of(noise.second);
	}

	static ColumnOctave[] of(PerlinNoise noise) {
		var octaves = new ColumnOctave[noise.noiseLevels.length];
		for (int i = 0; i < octaves.length; i++) {
			octaves[i] = noise.noiseLevels[i] == null ? null : new ColumnOctave(noise.noiseLevels[i]);
		}
		return octaves;
	}

	double at(double x, double y, double z) {
		long bitsX = Double.doubleToRawLongBits(x);
		long bitsZ = Double.doubleToRawLongBits(z);
		if (!hasLast || bitsX != lastX || bitsZ != lastZ) {
			lastX = bitsX;
			lastZ = bitsZ;
			hasLast = true;
			isColumn = false;
			return noise.getValue(x, y, z);
		}
		if (!isColumn) {
			moveTo(noise.first, first, x, z);
			moveTo(noise.second, second, x * SECOND, z * SECOND);
			isColumn = true;
		}
		return (sum(noise.first, first, y) + sum(noise.second, second, y * SECOND)) * noise.valueFactor;
	}

	private static void moveTo(PerlinNoise noise, ColumnOctave[] octaves, double x, double z) {
		double scale = noise.lowestFreqInputFactor;
		for (var octave : octaves) {
			if (octave != null) {
				octave.moveTo(PerlinNoise.wrap(x * scale), PerlinNoise.wrap(z * scale));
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
				sum += noise.amplitudes.getDouble(i) * octaves[i].at(PerlinNoise.wrap(y * scale), 0, 0) * weight;
			}
			scale *= 2;
			weight /= 2;
		}
		return sum;
	}
}
