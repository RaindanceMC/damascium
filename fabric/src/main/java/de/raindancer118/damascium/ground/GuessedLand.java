package de.raindancer118.damascium.ground;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.util.KeyDispatchDataCodec;

/**
 * Finds out how high the land is at one place without making it. Minecraft computes whole chunks from top to bottom, this only asks for a
 * few places around where the ground should be. Not for several threads at once.
 */
public final class GuessedLand {
	/** Two heights that are both inside of every world, to find out how the depth changes with the height. */
	private static final int LOW = 0;
	private static final int HIGH = 64;
	/** Cells of Minecraft's ground are so high. */
	private static final int STEP = 8;
	/** Below that far it is no ground any more but a cave. */
	private static final int DEEPEST = 5 * STEP;

	/** Has the same value at every height and remembers the last one, because the same place is asked for again and again. */
	private static final class Level implements DensityFunction.SimpleFunction {
		private final DensityFunction of;
		private int x;
		private int z;
		private double value;
		private boolean isKnown;

		Level(DensityFunction of) {
			this.of = of;
		}

		@Override
		public double compute(FunctionContext place) {
			if (!isKnown || x != place.blockX() || z != place.blockZ()) {
				x = place.blockX();
				z = place.blockZ();
				value = of.compute(new DensityFunction.SinglePointContext(x, 0, z));
				isKnown = true;
			}
			return value;
		}

		@Override
		public double minValue() {
			return of.minValue();
		}

		@Override
		public double maxValue() {
			return of.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}

	private final Map<DensityFunction, DensityFunction> known = new HashMap<>();
	private final DensityFunction depth;
	private final DensityFunction density;
	private final Climate.Sampler climate;
	private final BiomeSource biomes;
	private final int bottom;
	private final int top;
	private final int sea;

	public GuessedLand(NoiseGeneratorSettings settings, RandomState random, BiomeSource biomes) {
		var router = random.router();
		depth = router.depth().mapAll(this::remembered);
		density = router.finalDensity().mapAll(this::remembered);
		var sampler = random.sampler();
		climate = new Climate.Sampler(sampler.temperature().mapAll(this::remembered), sampler.humidity().mapAll(this::remembered),
				sampler.continentalness().mapAll(this::remembered), sampler.erosion().mapAll(this::remembered), depth,
				sampler.weirdness().mapAll(this::remembered), sampler.spawnTarget());
		this.biomes = biomes;
		bottom = settings.noiseSettings().minY();
		top = bottom + settings.noiseSettings().height() - 1;
		sea = settings.seaLevel();
	}

	/** Equal ones become the same, so that all of them share what they know. */
	private DensityFunction remembered(DensityFunction function) {
		return known.computeIfAbsent(function, same -> switch (same) {
			case DensityFunctions.Marker marker when isLevel(marker) -> new Level(marker.wrapped());
			case DensityFunctions.Marker marker -> marker.wrapped();
			default -> same;
		});
	}

	private static boolean isLevel(DensityFunctions.Marker marker) {
		return marker.type() == DensityFunctions.Marker.Type.FlatCache || marker.type() == DensityFunctions.Marker.Type.Cache2D;
	}

	/** @return the first block above the ground, without water, trees and what lies on it */
	public int height(int x, int z) {
		int start = mean(x, z);
		int y = start;
		if (isSolid(x, y, z)) {
			while (y + STEP <= top && isSolid(x, y + STEP, z)) {
				y += STEP;
			}
		} else {
			int lowest = Math.max(bottom, start - DEEPEST);
			do {
				y -= STEP;
			} while (y > lowest && !isSolid(x, y, z));
			if (y <= lowest) {
				return start;
			}
		}
		for (int step = STEP / 2; step > 0; step /= 2) {
			y += isSolid(x, y + step, z) ? step : 0;
		}
		return y + 1;
	}

	/** Where the ground would be without the noise that makes it rough. The depth is 0 there and changes evenly with the height. */
	private int mean(int x, int z) {
		double low = depth.compute(new DensityFunction.SinglePointContext(x, LOW, z));
		double high = depth.compute(new DensityFunction.SinglePointContext(x, HIGH, z));
		return low > high ? (int) Math.clamp(LOW + low * (HIGH - LOW) / (low - high), bottom, top) : sea;
	}

	private boolean isSolid(int x, int y, int z) {
		return density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0;
	}

	/** @param height as {@link #height} says */
	public Holder<Biome> biome(int x, int height, int z) {
		return biomes.getNoiseBiome(x >> 2, height >> 2, z >> 2, climate);
	}

	/** @param height as {@link #height} says */
	public boolean isSnowy(Holder<Biome> biome, int x, int height, int z) {
		return biome.value().coldEnoughToSnow(new BlockPos(x, height, z));
	}
}
