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
 * Takes the place of a noise in a single chunk, and knows that most questions come from one column. See docs/proof/ground.md, theorem 8.
 */
public abstract class ColumnCache implements DensityFunction {
	private static final boolean MINECRAFTS = Stream
			.of(BlendedNoise.class, ImprovedNoise.class, NormalNoise.class, PerlinNoise.class, SimplexNoise.class, Mth.class,
					DensityFunctions.Noise.class, DensityFunctions.WeirdScaledSampler.class, DensityFunction.NoiseHolder.class)
			.noneMatch(ForeignMixins::isIn);

	private final DensityFunction original;

	private ColumnCache(DensityFunction original) {
		this.original = original;
	}

	/** @return the same function, or a faster one with the same values */
	public static DensityFunction of(DensityFunction function) {
		if (!MINECRAFTS) {
			return function;
		}
		return switch (function) {
			case DensityFunctions.Noise noise when noise.noise().noise() != null -> new Plain(noise);
			case DensityFunctions.WeirdScaledSampler noise when noise.noise().noise() != null -> new Weird(noise);
			case BlendedNoise noise when noise.getClass() == BlendedNoise.class -> new Blended(noise);
			default -> function;
		};
	}

	/** @return Minecraft's */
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

	/** Only depends on the place, so whoever asks does not have to tell more than that. */
	static final class Plain extends ColumnCache {
		private final double scale;
		private final double scaleY;
		private final ColumnNoise octaves;

		Plain(DensityFunctions.Noise noise) {
			super(noise);
			scale = noise.xzScale();
			scaleY = noise.yScale();
			octaves = new ColumnNoise(noise.noise().noise());
		}

		@Override
		public double compute(FunctionContext place) {
			return octaves.at(place.blockX() * scale, place.blockY() * scaleY, place.blockZ() * scale);
		}
	}

	private static final class Weird extends ColumnCache {
		private final DensityFunctions.WeirdScaledSampler noise;
		private final ColumnNoise octaves;

		Weird(DensityFunctions.WeirdScaledSampler noise) {
			super(noise);
			this.noise = noise;
			octaves = new ColumnNoise(noise.noise().noise());
		}

		@Override
		public double compute(FunctionContext place) {
			return find(place, noise.input().compute(place));
		}

		@Override
		public void fillArray(double[] values, ContextProvider places) {
			noise.input().fillArray(values, places);
			for (int i = 0; i < values.length; i++) {
				values[i] = find(places.forIndex(i), values[i]);
			}
		}

		private double find(FunctionContext place, double input) {
			double rarity = noise.rarityValueMapper().mapper.get(input);
			return rarity * Math.abs(octaves.at(place.blockX() / rarity, place.blockY() / rarity, place.blockZ() / rarity));
		}
	}

	private static final class Blended extends ColumnCache {
		private static final int MAIN = 8;
		private static final int LIMITS = 16;

		private final BlendedNoise noise;
		/** From the finest to the coarsest one. */
		private final ColumnOctave[] main;
		private final ColumnOctave[] lower;
		private final ColumnOctave[] upper;
		private int lastX;
		private int lastZ;
		private boolean hasLast;
		private boolean isColumn;

		Blended(BlendedNoise noise) {
			super(noise);
			this.noise = noise;
			main = of(noise.mainNoise, MAIN);
			lower = of(noise.minLimitNoise, LIMITS);
			upper = of(noise.maxLimitNoise, LIMITS);
		}

		private static ColumnOctave[] of(PerlinNoise noise, int count) {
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
				isColumn = false;
				return noise.compute(place);
			}
			if (!isColumn) {
				double farX = x * noise.xzMultiplier;
				double farZ = z * noise.xzMultiplier;
				moveTo(main, farX / noise.xzFactor, farZ / noise.xzFactor);
				moveTo(lower, farX, farZ);
				moveTo(upper, farX, farZ);
				isColumn = true;
			}
			double y = place.blockY() * noise.yMultiplier;
			double step = noise.yMultiplier * noise.smearScaleMultiplier;
			double between = (sum(main, y / noise.yFactor, step / noise.yFactor) / 10 + 1) / 2;
			return Mth.clampedLerp((between >= 1 ? 0 : sum(lower, y, step)) / 512, (between <= 0 ? 0 : sum(upper, y, step)) / 512, between)
					/ 128;
		}

		private static void moveTo(ColumnOctave[] octaves, double x, double z) {
			double scale = 1;
			for (var octave : octaves) {
				if (octave != null) {
					octave.moveTo(PerlinNoise.wrap(x * scale), PerlinNoise.wrap(z * scale));
				}
				scale /= 2;
			}
		}

		private static double sum(ColumnOctave[] octaves, double y, double step) {
			double sum = 0;
			double scale = 1;
			for (var octave : octaves) {
				if (octave != null) {
					sum += octave.at(PerlinNoise.wrap(y * scale), step * scale, y * scale) / scale;
				}
				scale /= 2;
			}
			return sum;
		}
	}
}
