package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AquiferLevelsTest {
	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	private static Aquifer.NoiseBasedAquifer aquifer(Planet planet, int x, int z) {
		return (Aquifer.NoiseBasedAquifer) planet.noise(planet.empty(x, z)).aquifer();
	}

	@Test
	void theyAreTheOnesThatMinecraftFinds() {
		int shared = 0;
		int wet = 0;
		for (var planet : List.of(Planet.overworld(4), Planet.amplified(5), Planet.shaped(NoiseGeneratorSettings.LARGE_BIOMES, 6))) {
			for (int chunk = 0; chunk < 12; chunk++) {
				var with = aquifer(planet, 40 + chunk % 4, chunk / 4 - 1);
				var without = aquifer(planet, 40 + chunk % 4, chunk / 4 - 1);
				var springs = ((AquiferLevels.Owner) (Object) planet.random).damascium$aquiferLevels();
				assertNotNull(springs);
				((AquiferLevels.User) without).damascium$setAquiferLevels(null);
				for (int y = -64; y < planet.height.getMaxBuildHeight(); y += 12) {
					for (int cell = 0; cell < 9; cell++) {
						int x = (40 + chunk % 4) * 16 + cell % 3 * 16 - 16;
						int z = (chunk / 4 - 1) * 16 + cell / 3 * 16 - 16;
						// Places that a spring may have, seen by chunks that have stored the column and by some that have not
						for (int i = 0; i < 4; i++) {
							var place = BlockPos.asLong(x + i * 3, y + i, z + 9 - i * 2);
							((AquiferLevels.User) with).damascium$setAquiferLevels(springs);
							var expected = fresh(without, place);
							var fluid = fresh(with, place);
							assertEquals(expected.fluidLevel, fluid.fluidLevel, "Level of " + place);
							assertSame(expected.at(Integer.MIN_VALUE), fluid.at(Integer.MIN_VALUE));
							shared += fluid != expected && springs.get(x + i * 3, y + i, z + 9 - i * 2, true) != null ? 1 : 0;
							wet += fluid.fluidLevel > y ? 1 : 0;
						}
					}
				}
			}
		}
		assertTrue(shared > 1000, "Only shared " + shared);
		assertTrue(wet > 1000, "Only " + wet + " with water");
	}

	/** Without what the aquifer remembers itself. */
	private static Aquifer.FluidStatus fresh(Aquifer.NoiseBasedAquifer aquifer, long place) {
		Arrays.fill(aquifer.aquiferCache, null);
		return aquifer.getAquiferStatus(place);
	}

	@Test
	void neighborsFindEachOthers() {
		var planet = Planet.overworld(7);
		planet.addStone(chunk(planet, 0, 0));
		var springs = ((AquiferLevels.Owner) (Object) planet.random).damascium$aquiferLevels();
		var here = aquifer(planet, 1, 0);
		int known = 0;
		int asked = 0;
		for (int y = -5; y < 5; y++) {
			for (int z = 0; z < 2; z++) {
				long place = place(here, 1, y, z);
				int x = BlockPos.getX(place);
				int deep = BlockPos.getZ(place);
				asked++;
				known += springs.get(x, BlockPos.getY(place), deep, false) != null
						|| springs.get(x, BlockPos.getY(place), deep, true) != null ? 1 : 0;
			}
		}
		assertTrue(known > 0, "None of " + asked);
	}

	private static ProtoChunk chunk(Planet planet, int x, int z) {
		var chunk = planet.empty(x, z);
		planet.addBiomes(chunk);
		return chunk;
	}

	private static long place(Aquifer.NoiseBasedAquifer aquifer, int x, int y, int z) {
		var random = aquifer.positionalRandomFactory.at(x, y, z);
		return BlockPos.asLong(x * 16 + random.nextInt(10), y * 12 + random.nextInt(9), z * 16 + random.nextInt(10));
	}

	@Test
	void refusesWhatItCannotKnow() {
		var router = Planet.overworld(1).random.router();
		assertTrue(AquiferLevels.isKnown(router));
		var slope = DensityFunctions.yClampedGradient(0, 100, 0, 1);
		// The value would belong to whichever height was asked for first
		assertFalse(AquiferLevels.isKnown(with(router, depth -> DensityFunctions.cache2d(slope))));
		assertFalse(AquiferLevels.isKnown(with(router, depth -> DensityFunctions.flatCache(DensityFunctions.add(depth, slope)))));
		assertFalse(AquiferLevels.isKnown(with(router, depth -> DensityFunctions.add(depth, new SomebodyElses()))));
		assertTrue(AquiferLevels.isKnown(with(router, depth -> DensityFunctions.add(depth, slope))));
		assertTrue(AquiferLevels.isKnown(with(router, depth -> DensityFunctions.cache2d(DensityFunctions.constant(3)))));
	}

	private static final class SomebodyElses implements DensityFunction.SimpleFunction {
		@Override
		public double compute(FunctionContext place) {
			return 0;
		}

		@Override
		public double minValue() {
			return 0;
		}

		@Override
		public double maxValue() {
			return 0;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}

	private static NoiseRouter with(NoiseRouter router, UnaryOperator<DensityFunction> change) {
		return new NoiseRouter(router.barrierNoise(), router.fluidLevelFloodednessNoise(), router.fluidLevelSpreadNoise(),
				router.lavaNoise(), router.temperature(), router.vegetation(), router.continents(), router.erosion(),
				change.apply(router.depth()), router.ridges(), router.initialDensityWithoutJaggedness(), router.finalDensity(),
				router.veinToggle(), router.veinRidged(), router.veinGap());
	}
}
