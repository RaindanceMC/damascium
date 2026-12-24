package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;

/**
 * Finds the biomes of one chunk. Only the depth is computed for each of the 1536 places, the other five climate values once per column, and
 * {@link BiomeLayers} replaces most of the search. Theorem 5 of docs/proof/ground.md.
 */
public final class BiomeColumns implements BiomeResolver {
	private static final boolean IS_UNCHANGED = Stream.of(MultiNoiseBiomeSource.class, Climate.class, Climate.Parameter.class,
			Climate.ParameterList.class, Climate.RTree.class, Climate.RTree.Leaf.class, Climate.RTree.Node.class,
			Climate.RTree.SubTree.class, Climate.Sampler.class, Climate.TargetPoint.class, DensityFunctions.Constant.class,
			DensityFunctions.ShiftedNoise.class, NoiseChunk.class, NoiseChunk.Cache2D.class, NoiseChunk.FlatCache.class)
			.noneMatch(ForeignMixins::isIn);

	private final DensityFunction depth;
	private final Climate.RTree<Holder<Biome>> tree;
	private final BiomeLayers.Search<Holder<Biome>> search;

	private BiomeColumns(BiomeLayers<Holder<Biome>> layers, Climate.Sampler climate, ChunkPos chunk) {
		depth = climate.depth();
		tree = layers.tree();
		var climates = new long[16][];
		for (int i = 0; i < 16; i++) {
			var place = new DensityFunction.SinglePointContext(chunk.getMinBlockX() + i / 4 * 4, 0, chunk.getMinBlockZ() + i % 4 * 4);
			climates[i] = new long[] {quantized(climate.temperature(), place), quantized(climate.humidity(), place),
				quantized(climate.continentalness(), place), quantized(climate.erosion(), place), 0, quantized(climate.weirdness(), place),
				0};
		}
		search = new BiomeLayers.Search<>(layers, climates, tree.lastResult.get());
	}

	/** @return what finds the biomes of the chunk, or null if Minecraft has to do it itself */
	@SuppressWarnings("unchecked")
	public static BiomeColumns of(BiomeResolver biomes, Climate.Sampler climate, ChunkPos chunk) {
		if (!IS_UNCHANGED || biomes.getClass() != MultiNoiseBiomeSource.class
				|| !Stream.of(climate.temperature(), climate.humidity(), climate.continentalness(), climate.erosion(), climate.weirdness())
						.allMatch(BiomeColumns::isLevel)) {
			return null;
		}
		var layers = ((LayeredClimates) ((MultiNoiseBiomeSource) biomes).parameters()).damascium$layers();
		return layers == null ? null : new BiomeColumns((BiomeLayers<Holder<Biome>>) layers, climate, chunk);
	}

	/** @return whether the function has the same value at every height, for columns that are in the chunk */
	private static boolean isLevel(DensityFunction function) {
		return switch (function) {
			case NoiseChunk.FlatCache cache -> true;
			case NoiseChunk.Cache2D cache -> isLevel(cache.wrapped());
			case DensityFunctions.Constant constant -> true;
			case DensityFunctions.ShiftedNoise noise -> noise.yScale() == 0 && noise.shiftY() instanceof DensityFunctions.Constant constant
					&& Double.doubleToRawLongBits(constant.value()) != Double.doubleToRawLongBits(-0.0) && isLevel(noise.shiftX())
					&& isLevel(noise.shiftZ());
			default -> false;
		};
	}

	private static long quantized(DensityFunction function, DensityFunction.FunctionContext place) {
		return Climate.quantizeCoord((float) function.compute(place));
	}

	@Override
	public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler climate) {
		var place = new DensityFunction.SinglePointContext(QuartPos.toBlock(x), QuartPos.toBlock(y), QuartPos.toBlock(z));
		return search.find((x & 3) << 2 | z & 3, quantized(depth, place)).value;
	}

	/** Minecraft's next search in this thread begins with the last result, so it has to be the same as without this class. */
	public void storeLastResult() {
		tree.lastResult.set(search.last);
	}
}
