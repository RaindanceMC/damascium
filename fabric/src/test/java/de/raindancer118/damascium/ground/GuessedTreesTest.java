package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.BlobFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.junit.jupiter.api.Test;

class GuessedTreesTest {
	private final Planet planet = Planet.overworld(7);
	private final GuessedTrees trees = new GuessedTrees();

	private List<GuessedTrees.Kind> in(ResourceKey<Biome> biome) {
		return trees.of(planet.biome(biome));
	}

	private Set<Block> leaves(ResourceKey<Biome> biome) {
		return in(biome).stream().map(kind -> kind.leaves().getBlock()).collect(Collectors.toSet());
	}

	private double perChunk(ResourceKey<Biome> biome) {
		return in(biome).stream().mapToDouble(GuessedTrees.Kind::perChunk).sum();
	}

	@Test
	void everyBiomeHasItsOwnTrees() {
		assertEquals(Set.of(Blocks.OAK_LEAVES, Blocks.BIRCH_LEAVES), leaves(Biomes.FOREST));
		assertEquals(Set.of(Blocks.SPRUCE_LEAVES), leaves(Biomes.TAIGA));
		assertEquals(Set.of(Blocks.CHERRY_LEAVES), leaves(Biomes.CHERRY_GROVE));
		assertTrue(leaves(Biomes.SAVANNA).contains(Blocks.ACACIA_LEAVES));
		assertTrue(leaves(Biomes.JUNGLE).contains(Blocks.JUNGLE_LEAVES));
		assertEquals(Blocks.BIRCH_LOG, in(Biomes.BIRCH_FOREST).getFirst().log().getBlock());
		assertTrue(in(Biomes.DESERT).isEmpty());
	}

	@Test
	void thereAreAsManyAsTheBiomeAsksFor() {
		assertEquals(10.1, perChunk(Biomes.FOREST), 1.5);
		assertEquals(10.1, perChunk(Biomes.TAIGA), 1.5);
		assertEquals(1.1, perChunk(Biomes.SAVANNA), 0.3);
		assertTrue(perChunk(Biomes.PLAINS) < 0.2, "plains");
		assertTrue(perChunk(Biomes.JUNGLE) > 20, "jungle");
	}

	/** Another mod may ask the world where its trees go. Then only those are missing, and not the land around them. */
	@Test
	void whatCannotBeCountedIsLeftOut() {
		var step = new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.TREE, null)), List.of(new RepeatingPlacement() {
			@Override
			protected int count(RandomSource random, BlockPos pos) {
				throw new IllegalStateException("no world");
			}

			@Override
			public PlacementModifierType<?> type() {
				return PlacementModifierType.COUNT;
			}
		}));
		assertEquals(0, GuessedTrees.triesSafely(step));
	}

	@Test
	void theyGrowAsInTheWorld() {
		for (var kind : in(Biomes.TAIGA)) {
			for (var shape : kind.shapes()) {
				assertTrue(shape.height() > 6 && shape.height() < 16, shape.height() + " high");
				assertTrue(shape.radius() > 1 && shape.radius() < 4, shape.radius() + " wide");
				assertTrue(shape.hasTrunk(0, 0, 0));
				assertEquals(shape.height(), shape.top(0, 0, 0));
				assertTrue(shape.top(0, 1, 0) > shape.top(0, 2, 0), "narrow at the top");
			}
		}
	}

	/** What NeoForge does to every trunk of Minecraft. */
	@Test
	void aTrunkMayAskTheGroundBelow() {
		var kind = kindOf(world -> assertTrue(((LevelReader) world).getBlockState(BlockPos.ZERO).isAir()));
		assertTrue(kind.shapes().getFirst().height() > 4);
	}

	@Test
	void aTreeThatNeedsARealWorldIsLeftOut() {
		assertNull(kindOf(world -> ((ServerLevelAccessor) world).getLevel()));
	}

	/** An oak that asks this before it grows. */
	private static GuessedTrees.Kind kindOf(Consumer<LevelSimulatedReader> question) {
		var trunk = new StraightTrunkPlacer(5, 0, 0) {
			@Override
			public List<FoliagePlacer.FoliageAttachment> placeTrunk(LevelSimulatedReader world, BiConsumer<BlockPos, BlockState> logs,
					RandomSource random, int height, BlockPos pos, TreeConfiguration tree) {
				question.accept(world);
				return super.placeTrunk(world, logs, random, height, pos, tree);
			}
		};
		return new GuessedTrees().kindOf(new TreeConfiguration.TreeConfigurationBuilder(BlockStateProvider.simple(Blocks.OAK_LOG), trunk,
				BlockStateProvider.simple(Blocks.OAK_LEAVES), new BlobFoliagePlacer(ConstantInt.of(2), ConstantInt.of(0), 3),
				new TwoLayersFeatureSize(1, 0, 1)).build());
	}

	/** None of them needs a world. */
	@Test
	void everyTreeOfMinecraftCanGrow() {
		int kinds = 0;
		for (var biome : planet.biomes().holders().toList()) {
			for (var kind : trees.of(biome)) {
				kinds++;
				assertTrue(kind.perChunk() > 0);
				kind.shapes().forEach(shape -> assertTrue(shape.height() > 0 && shape.radius() > 0, biome + " " + kind.leaves()));
			}
		}
		assertTrue(kinds > 50, kinds + " kinds");
	}
}
