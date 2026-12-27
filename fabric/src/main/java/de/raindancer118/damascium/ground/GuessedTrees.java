package de.raindancer118.damascium.ground;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.RandomBooleanFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which trees grow in a biome, how many, and what they look like. For that it lets a few of each kind grow where there is nothing else, so
 * those of data packs and other mods look right as well. Always the same ones. Not for several threads at once.
 */
public final class GuessedTrees {
	/**
	 * Trees that are alike.
	 *
	 * @param perChunk how many of them the biome asks for. Where they stand too close, some do not grow
	 * @param shapes a few of them, never empty
	 */
	public record Kind(BlockState log, BlockState leaves, float perChunk, List<TreeShape> shapes) {}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final int SHAPES = 4;
	/** For the mean of what is different in each chunk. */
	private static final int CHUNKS = 256;
	/** Fewer than one in so many chunks are not worth it. */
	private static final float LEAST = 1 / 200F;
	private static final long SEED = 118;

	/** Null for what does not grow at all. */
	private final Map<TreeConfiguration, Kind> known = new IdentityHashMap<>();

	/** @return the most common ones first */
	public List<Kind> of(Holder<Biome> biome) {
		var trees = new IdentityHashMap<TreeConfiguration, Float>();
		for (var step : biome.value().getGenerationSettings().features()) {
			step.forEach(feature -> collect(feature.value(), 1, trees));
		}
		var kinds = new ArrayList<Kind>();
		trees.forEach((tree, perChunk) -> {
			var kind = perChunk < LEAST ? null : kindOf(tree);
			if (kind != null) {
				kinds.add(new Kind(kind.log, kind.leaves, perChunk, kind.shapes));
			}
		});
		kinds.sort(Comparator.comparing(kind -> -kind.perChunk));
		return kinds;
	}

	/** @return null if there is nothing to see of it */
	Kind kindOf(TreeConfiguration tree) {
		if (!known.containsKey(tree)) {
			known.put(tree, growSafely(tree));
		}
		return known.get(tree);
	}

	/** @param share how many times per chunk somebody tries to place it */
	private static void collect(PlacedFeature feature, float share, Map<TreeConfiguration, Float> trees) {
		var config = feature.feature().value().config();
		if (feature.getFeatures().noneMatch(any -> any.config() instanceof TreeConfiguration)) {
			return;
		}
		float tries = share * triesSafely(feature);
		switch (config) {
			case TreeConfiguration tree -> trees.merge(tree, tries, Float::sum);
			case RandomFeatureConfiguration some -> {
				for (var one : some.features) {
					collect(one.feature.value(), tries * one.chance, trees);
					tries *= 1 - one.chance;
				}
				collect(some.defaultFeature.value(), tries, trees);
			}
			case SimpleRandomFeatureConfiguration any -> {
				float each = tries / any.features.size();
				any.features.forEach(one -> collect(one.value(), each, trees));
			}
			case RandomBooleanFeatureConfiguration either -> {
				collect(either.featureTrue.value(), tries / 2, trees);
				collect(either.featureFalse.value(), tries / 2, trees);
			}
			default -> {
			}
		}
	}

	/** Other mods have rules of their own, and those may want more of a world than there is. */
	static float triesSafely(PlacedFeature feature) {
		try {
			return tries(feature.placement());
		} catch (RuntimeException failure) {
			LOG.warn("Far away, some trees are left out because nobody can say how many there are", failure);
			return 0;
		}
	}

	/** Only some of the rules ask for a world, and these do not say how many there are. */
	private static float tries(List<PlacementModifier> rules) {
		var random = RandomSource.create(SEED);
		float tries = 1;
		for (var rule : rules) {
			if (rule instanceof RepeatingPlacement || rule instanceof RarityFilter) {
				long sum = 0;
				for (int i = 0; i < CHUNKS; i++) {
					sum += rule.getPositions(null, random, new BlockPos(i % 16 * 100, 0, i / 16 * 100)).count();
				}
				tries *= sum / (float) CHUNKS;
			}
		}
		return tries;
	}

	/** Trees of other mods may want more of a world than there is. Then only they are missing, and not all land. */
	private static Kind growSafely(TreeConfiguration tree) {
		try {
			return grow(tree);
		} catch (RuntimeException failure) {
			LOG.warn("Far away, trees with {} are left out because they do not grow", tree.trunkPlacer.getClass().getName(), failure);
			return null;
		}
	}

	/** @return null if nothing green comes out */
	private static Kind grow(TreeConfiguration tree) {
		var random = RandomSource.create(SEED);
		var shapes = Stream.generate(() -> grow(tree, random)).limit(SHAPES).filter(shape -> shape.height() > 0).toList();
		var log = tree.trunkProvider.getState(random, BlockPos.ZERO).getBlock().defaultBlockState();
		var leaves = tree.foliageProvider.getState(random, BlockPos.ZERO).getBlock().defaultBlockState();
		return shapes.isEmpty() ? null : new Kind(log, leaves, 0, shapes);
	}

	/** As {@code TreeFeature} does it. */
	private static TreeShape grow(TreeConfiguration tree, RandomSource random) {
		var shape = new TreeShape.Builder();
		int height = tree.trunkPlacer.getTreeHeight(random);
		int crown = tree.foliagePlacer.foliageHeight(random, height, tree);
		int radius = tree.foliagePlacer.foliageRadius(random, height - crown);
		var trunk = tree.rootPlacer.map(roots -> roots.getTrunkOrigin(BlockPos.ZERO, random)).orElse(BlockPos.ZERO);
		var leaves = new FoliagePlacer.FoliageSetter() {
			private final LongOpenHashSet all = new LongOpenHashSet();

			@Override
			public void set(BlockPos pos, BlockState state) {
				all.add(pos.asLong());
				shape.leaf(pos.getX(), pos.getY(), pos.getZ());
			}

			@Override
			public boolean isSet(BlockPos pos) {
				return all.contains(pos.asLong());
			}
		};
		tree.trunkPlacer
				.placeTrunk(Nowhere.INSTANCE, (pos, state) -> shape.log(pos.getX(), pos.getY() - trunk.getY(), pos.getZ()), random, height,
						trunk, tree)
				.forEach(end -> tree.foliagePlacer.createFoliage(Nowhere.INSTANCE, leaves, random, tree, height, end, crown, radius));
		return shape.build();
	}
}
