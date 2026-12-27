package de.raindancer118.damascium.ground;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;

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

	private final DensitySampler.Bound depth;
	private final DensitySampler.Bound density;
	private final NoiseBiomeResolver biomes;
	private final int bottom;
	private final int top;
	private final int sea;

	public GuessedLand(NoiseGeneratorSettings settings, RandomState random, BiomeSource biomes) {
		// Remembers what does not depend on the height, because the same place is asked for again and again
		var memory = SamplerContext.builder().enableCaches().build();
		var router = settings.noiseRouter();
		depth = random.getSampler(exact(router.depth())).bind(memory);
		density = random.getSampler(exact(router.finalDensity())).bind(memory);
		this.biomes = biomes.createResolver(random.createClimateSampler(memory));
		bottom = settings.noiseSettings().minY();
		top = bottom + settings.noiseSettings().height() - 1;
		sea = settings.seaLevel();
	}

	/** Minecraft knows only some places and mixes them for those in between. That takes eight answers for one. */
	private static DensityFunction exact(DensityFunction function) {
		return new DfRewriteRule() {
			@Override
			public DensityFunction rewrite(DensityFunction any) {
				var known = DfRewriteRule.INLINE_REFERENCE.rewrite(any);
				return known instanceof UpscaleFunction upscaled ? rewrite(upscaled.input()) : known.rewriteChildren(this);
			}
		}.rewrite(function);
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
		double low = depth.sampleValue(x, LOW, z);
		double high = depth.sampleValue(x, HIGH, z);
		return low > high ? (int) Math.clamp(LOW + low * (HIGH - LOW) / (low - high), bottom, top) : sea;
	}

	private boolean isSolid(int x, int y, int z) {
		return density.sampleValue(x, y, z) > 0;
	}

	/** @param height as {@link #height} says */
	public Holder<Biome> biome(int x, int height, int z) {
		return biomes.getNoiseBiome(x >> 2, height >> 2, z >> 2);
	}

	/** @param height as {@link #height} says */
	public boolean isSnowy(Holder<Biome> biome, int x, int height, int z) {
		return biome.value().coldEnoughToSnow(new BlockPos(x, height, z), sea);
	}
}
