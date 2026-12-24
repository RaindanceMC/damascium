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
 * The biomes of one chunk. Only the depth is asked for in every place, the rest of the climate once per column. docs/proof/ground.md,
 * theorem 5.
 */
public final class BiomeColumns implements BiomeResolver {
	private static final boolean MINECRAFTS = Stream.of(MultiNoiseBiomeSource.class, Climate.class, Climate.Parameter.class,
			Climate.ParameterList.class, Climate.RTree.class, Climate.RTree.Leaf.class, Climate.RTree.Node.class,
			Climate.RTree.SubTree.class, Climate.Sampler.class, Climate.TargetPoint.class, DensityFunctions.Constant.class,
			DensityFunctions.ShiftedNoise.class, NoiseChunk.class, NoiseChunk.Cache2D.class, NoiseChunk.FlatCache.class)
			.noneMatch(ForeignMixins::isIn);

	private final DensityFunction depth;
	private final Climate.RTree<Holder<Biome>> tree;
	private final BiomeLayers.Search<Holder<Biome>> search;

	/** @return how to look up the biomes of the chunk, or null if that takes Minecraft's way */
	@SuppressWarnings("unchecked")
	public static BiomeColumns of(BiomeResolver biomes, Climate.Sampler climate, ChunkPos chunk) {
		if (!MINECRAFTS || biomes.getClass() != MultiNoiseBiomeSource.class
				|| !(isLevel(climate.temperature()) && isLevel(climate.humidity()) && isLevel(climate.continentalness())
						&& isLevel(climate.erosion()) && isLevel(climate.weirdness()))) {
			return null;
		}
		var layers = ((LayeredClimates) ((MultiNoiseBiomeSource) biomes).parameters()).damascium$layers();
		return layers == null ? null : new BiomeColumns((BiomeLayers<Holder<Biome>>) layers, climate, chunk);
	}

	/** @return whether the function has the same value at every height, for columns that are in the chunk */
	private static boolean isLevel(DensityFunction function) {
		return switch (function) {
			case NoiseChunk.FlatCache stored -> true;
			case NoiseChunk.Cache2D stored -> isLevel(stored.wrapped());
			case DensityFunctions.Constant constant -> true;
			case DensityFunctions.ShiftedNoise noise -> noise.yScale() == 0 && noise.shiftY() instanceof DensityFunctions.Constant constant
					&& Double.doubleToRawLongBits(constant.value()) != Double.doubleToRawLongBits(-0.) && isLevel(noise.shiftX())
					&& isLevel(noise.shiftZ());
			default -> false;
		};
	}

	private BiomeColumns(BiomeLayers<Holder<Biome>> layers, Climate.Sampler climate, ChunkPos chunk) {
		depth = climate.depth();
		tree = layers.tree();
		var climates = new long[16][];
		for (int i = 0; i < 16; i++) {
			var place = new DensityFunction.SinglePointContext(chunk.getMinBlockX() + i / 4 * 4, 0, chunk.getMinBlockZ() + i % 4 * 4);
			climates[i] = new long[] {at(climate.temperature(), place), at(climate.humidity(), place), at(climate.continentalness(), place),
				at(climate.erosion(), place), 0, at(climate.weirdness(), place), 0};
		}
		search = new BiomeLayers.Search<>(layers, climates, tree.lastResult.get());
	}

	private static long at(DensityFunction function, DensityFunction.FunctionContext place) {
		return Climate.quantizeCoord((float) function.compute(place));
	}

	@Override
	public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler climate) {
		return search.find((x & 3) << 2 | z & 3,
				at(depth, new DensityFunction.SinglePointContext(QuartPos.toBlock(x), QuartPos.toBlock(y), QuartPos.toBlock(z)))).value;
	}

	/** Leaves the tree the way Minecraft would. */
	public void finish() {
		tree.lastResult.set(search.last);
	}
}
