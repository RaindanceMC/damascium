package de.raindancer118.damascium.ground;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/**
 * Computes each noise only once for a place. The six climate values of Minecraft use the same noises over and over: all of them are moved
 * by the same two, and the depth is made of three others. Theorem 15 of docs/proof/ground.md. Not for several threads at once.
 */
public final class SharedNoises implements DensityFunction.Visitor {
	/** Remembers the value at the last place. */
	private static final class Remembered implements DensityFunction.SimpleFunction {
		private final DensityFunction noise;
		private int x;
		private int y;
		private int z;
		private double value;
		private boolean isKnown;

		Remembered(DensityFunction noise) {
			this.noise = noise;
		}

		@Override
		public double compute(FunctionContext place) {
			if (!isKnown || x != place.blockX() || y != place.blockY() || z != place.blockZ()) {
				value = noise.compute(place);
				x = place.blockX();
				y = place.blockY();
				z = place.blockZ();
				isKnown = true;
			}
			return value;
		}

		@Override
		public double minValue() {
			return noise.minValue();
		}

		@Override
		public double maxValue() {
			return noise.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}

	private final Map<DensityFunction, DensityFunction> known = new HashMap<>();

	private SharedNoises() {}

	/** @return the same climate */
	public static Climate.Sampler in(Climate.Sampler climate) {
		var shared = new SharedNoises();
		return new Climate.Sampler(climate.temperature().mapAll(shared), climate.humidity().mapAll(shared),
				climate.continentalness().mapAll(shared), climate.erosion().mapAll(shared), climate.depth().mapAll(shared),
				climate.weirdness().mapAll(shared), climate.spawnTarget());
	}

	/** Equal ones become the same, so that all of them share what they know. */
	@Override
	public DensityFunction apply(DensityFunction function) {
		return known.computeIfAbsent(function, same -> isNoise(same) ? new Remembered(same) : same);
	}

	private static boolean isNoise(DensityFunction function) {
		return switch (function) {
			case DensityFunctions.Noise noise -> true;
			case DensityFunctions.ShiftedNoise noise -> true;
			case DensityFunctions.ShiftA noise -> true;
			case DensityFunctions.ShiftB noise -> true;
			case DensityFunctions.Shift noise -> true;
			default -> false;
		};
	}
}
