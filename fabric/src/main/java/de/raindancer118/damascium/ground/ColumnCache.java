package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.stream.Stream;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Takes the place of a noise in the functions of a single chunk. Most questions go up a column, so everything that only depends on x and z
 * is computed once with {@link ColumnOctave} and kept until the next column. Used by one thread at a time. Theorem 8 of
 * docs/proof/ground.md.
 */
public abstract class ColumnCache implements DensityFunction {
	private static final boolean IS_UNCHANGED = Stream
			.of(BlendedNoise.class, ImprovedNoise.class, NormalNoise.class, PerlinNoise.class, SimplexNoise.class, Mth.class,
					DensityFunctions.Noise.class, DensityFunctions.WeirdScaledSampler.class, DensityFunction.NoiseHolder.class)
			.noneMatch(ForeignMixins::isIn);

	private final DensityFunction original;

	private ColumnCache(DensityFunction original) {
		this.original = original;
	}

	/** @return the same function, or a faster one with the same values */
	public static DensityFunction of(DensityFunction function) {
		if (!IS_UNCHANGED) {
			return function;
		}
		return switch (function) {
			case DensityFunctions.Noise noise when noise.noise().noise() != null -> new Plain(noise);
			case DensityFunctions.WeirdScaledSampler noise when noise.noise().noise() != null -> new Weird(noise);
			case BlendedNoise noise when noise.getClass() == BlendedNoise.class -> new Blended(noise);
			default -> function;
		};
	}

	/** @return the function of Minecraft that this one replaces */
	final DensityFunction original() {
		return original;
	}

	@Override
	public final DensityFunction mapAll(Visitor visitor) {
		return visitor.apply(this);
	}

	@Override
	public void fillArray(double[] values, ContextProvider places) {
		places.fillAllDirectly(values, this);
	}

	@Override
	public final double minValue() {
		return original.minValue();
	}

	@Override
	public final double maxValue() {
		return original.maxValue();
	}

	@Override
	public final KeyDispatchDataCodec<? extends DensityFunction> codec() {
		return original.codec();
	}

	/** For {@link DensityFunctions.Noise}. Its value only depends on the position, not on the state of an interpolation. */
	static final class Plain extends ColumnCache {
		private final double scale;
		private final double scaleY;
		private final ColumnNoise noise;

		Plain(DensityFunctions.Noise original) {
			super(original);
			scale = original.xzScale();
			scaleY = original.yScale();
			noise = new ColumnNoise(original.noise().noise());
		}

		@Override
		public double compute(FunctionContext place) {
			return noise.valueAt(place.blockX() * scale, place.blockY() * scaleY, place.blockZ() * scale);
		}
	}

	/** For {@link DensityFunctions.WeirdScaledSampler}, in which another function decides about the scale. */
	private static final class Weird extends ColumnCache {
		private final DensityFunctions.WeirdScaledSampler original;
		private final ColumnNoise noise;

		Weird(DensityFunctions.WeirdScaledSampler original) {
			super(original);
			this.original = original;
			noise = new ColumnNoise(original.noise().noise());
		}

		@Override
		public double compute(FunctionContext place) {
			return compute(place, original.input().compute(place));
		}

		@Override
		public void fillArray(double[] values, ContextProvider places) {
			original.input().fillArray(values, places);
			for (int i = 0; i < values.length; i++) {
				values[i] = compute(places.forIndex(i), values[i]);
			}
		}

		private double compute(FunctionContext place, double input) {
			double rarity = original.rarityValueMapper().mapper.get(input);
			return rarity * Math.abs(noise.valueAt(place.blockX() / rarity, place.blockY() / rarity, place.blockZ() / rarity));
		}
	}

	/** For {@link BlendedNoise}, which blends two noises by a third one. */
	private static final class Blended extends ColumnCache {
		private static final int MAIN_OCTAVES = 8;
		private static final int LIMIT_OCTAVES = 16;

		private final BlendedNoise original;
		/** From the finest octave to the coarsest one. Null for those that do not exist. */
		private final ColumnOctave[] main;
		private final ColumnOctave[] lowerLimit;
		private final ColumnOctave[] upperLimit;
		private int lastX;
		private int lastZ;
		private boolean hasLast;
		/** Whether the octaves stand at the last column. */
		private boolean isColumnReady;

		Blended(BlendedNoise original) {
			super(original);
			this.original = original;
			main = octaves(original.mainNoise, MAIN_OCTAVES);
			lowerLimit = octaves(original.minLimitNoise, LIMIT_OCTAVES);
			upperLimit = octaves(original.maxLimitNoise, LIMIT_OCTAVES);
		}

		private static ColumnOctave[] octaves(PerlinNoise noise, int count) {
			var octaves = new ColumnOctave[count];
			for (int i = 0; i < count; i++) {
				var octave = noise.getOctaveNoise(i);
				octaves[i] = octave == null ? null : new ColumnOctave(octave);
			}
			return octaves;
		}

		@Override
		public double compute(FunctionContext place) {
			int x = place.blockX();
			int z = place.blockZ();
			if (!hasLast || x != lastX || z != lastZ) {
				lastX = x;
				lastZ = z;
				hasLast = true;
				isColumnReady = false;
				// Maybe nobody asks for a second value in this column, so it is not worth preparing yet
				return original.compute(place);
			}
			if (!isColumnReady) {
				double limitX = x * original.xzMultiplier;
				double limitZ = z * original.xzMultiplier;
				setColumn(main, limitX / original.xzFactor, limitZ / original.xzFactor);
				setColumn(lowerLimit, limitX, limitZ);
				setColumn(upperLimit, limitX, limitZ);
				isColumnReady = true;
			}
			double y = place.blockY() * original.yMultiplier;
			double step = original.yMultiplier * original.smearScaleMultiplier;
			double blend = (sum(main, y / original.yFactor, step / original.yFactor) / 10 + 1) / 2;
			double lower = blend >= 1 ? 0 : sum(lowerLimit, y, step);
			double upper = blend <= 0 ? 0 : sum(upperLimit, y, step);
			return Mth.clampedLerp(lower / 512, upper / 512, blend) / 128;
		}

		private static void setColumn(ColumnOctave[] octaves, double x, double z) {
			double scale = 1;
			for (var octave : octaves) {
				if (octave != null) {
					octave.setColumn(PerlinNoise.wrap(x * scale), PerlinNoise.wrap(z * scale));
				}
				scale /= 2;
			}
		}

		private static double sum(ColumnOctave[] octaves, double y, double step) {
			double sum = 0;
			double scale = 1;
			for (var octave : octaves) {
				if (octave != null) {
					sum += octave.valueAt(PerlinNoise.wrap(y * scale), step * scale, y * scale) / scale;
				}
				scale /= 2;
			}
			return sum;
		}
	}
}
