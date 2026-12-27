package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BlueprintTest {
	private static final List<Supplier<Planet>> WORLDS = List.of(() -> Planet.overworld(4), () -> Planet.nether(5), () -> Planet.end(6),
			() -> Planet.amplified(7), () -> Planet.inhabited(8), () -> Planet.shaped(NoiseGeneratorSettings.LARGE_BIOMES, 9),
			() -> Planet.shaped(NoiseGeneratorSettings.CAVES, 10), () -> Planet.shaped(NoiseGeneratorSettings.FLOATING_ISLANDS, 11));

	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	private static List<Blueprint> known(Planet planet) {
		return ((Blueprint.Owner) (Object) planet.random).damascium$blueprints();
	}

	private static NoiseChunk noise(Planet planet, int x, int z) {
		return planet.noise(planet.empty(x, z));
	}

	private static Blueprint.Functions functions(NoiseChunk chunk) {
		return ((GroundRules) chunk).damascium$functions();
	}

	/** Two chunks that have to be built alike, although the noises in them are different objects. */
	private static final class Twins {
		private final Map<DensityFunction, DensityFunction> pairs = new IdentityHashMap<>();
		private final Map<DensityFunction, DensityFunction> back = new IdentityHashMap<>();
		private final Random random = new Random(3);

		void compare(NoiseChunk expected, NoiseChunk found) throws ReflectiveOperationException {
			compareRecord(functions(expected).router(), functions(found).router());
			compare(functions(expected).density(), functions(found).density());
			compareOrder(expected.interpolators, found.interpolators);
			compareOrder(expected.cellCaches, found.cellCaches);
		}

		private void compareOrder(List<? extends DensityFunction> expected, List<? extends DensityFunction> found) {
			assertEquals(expected.size(), found.size());
			for (int i = 0; i < expected.size(); i++) {
				assertSame(pairs.get(expected.get(i)), found.get(i));
			}
		}

		private void compareRecord(Object expected, Object found) throws ReflectiveOperationException {
			for (var part : expected.getClass().getRecordComponents()) {
				part.getAccessor().setAccessible(true);
				var a = part.getAccessor().invoke(expected);
				var b = part.getAccessor().invoke(found);
				switch (a) {
					case DensityFunction function -> compare(function, (DensityFunction) b);
					case DensityFunction.NoiseHolder noise -> {
						assertEquals(noise.noiseData(), ((DensityFunction.NoiseHolder) b).noiseData());
						assertEquals(noise.getValue(1.25, 2.5, 3.75), ((DensityFunction.NoiseHolder) b).getValue(1.25, 2.5, 3.75));
					}
					case List<?> all when !all.isEmpty() && all.getFirst() instanceof DensityFunction -> {
						assertEquals(all.size(), ((List<?>) b).size());
						for (int i = 0; i < all.size(); i++) {
							compare((DensityFunction) all.get(i), (DensityFunction) ((List<?>) b).get(i));
						}
					}
					default -> assertEquals(a, b, part.getName());
				}
			}
		}

		private void compare(DensityFunction expected, DensityFunction found) throws ReflectiveOperationException {
			var before = pairs.putIfAbsent(expected, found);
			if (before != null) {
				assertSame(before, found);
				return;
			}
			assertNull(back.put(found, expected), "One in place of two");
			assertEquals(expected.minValue(), found.minValue());
			assertEquals(expected.maxValue(), found.maxValue());
			for (int i = 0; i < 12; i++) {
				var place = new DensityFunction.SinglePointContext(random.nextInt(4000) - 2000, random.nextInt(400) - 80,
						random.nextInt(4000) - 2000);
				assertEquals(Double.doubleToLongBits(expected.compute(place)), Double.doubleToLongBits(found.compute(place)));
			}
			if (expected instanceof DensityFunctions.Spline) {
				assertInstanceOf(SharedSpline.class, found);
				return;
			}
			assertEquals(expected.getClass(), found.getClass());
			if (expected instanceof NoiseChunk.FlatCache columns) {
				assertTrue(Arrays.deepEquals(columns.values, ((NoiseChunk.FlatCache) found).values));
			}
			if (expected instanceof DensityFunctions.MarkerOrMarked cache) {
				compare(cache.wrapped(), ((DensityFunctions.MarkerOrMarked) found).wrapped());
			} else if (expected instanceof Record) {
				compareRecord(expected, found);
			}
		}
	}

	@Test
	void everyChunkIsBuiltLikeMinecraftBuildsIt() throws ReflectiveOperationException {
		var random = new Random(118);
		for (var world : WORLDS) {
			var planet = world.get();
			assertEquals(List.of(), known(planet));
			noise(planet, 0, 0);
			assertEquals(1, known(planet).size());
			for (int i = 0; i < 4; i++) {
				int x = random.nextInt(2000) - 1000;
				int z = random.nextInt(2000) - 1000;
				assertNotNull(Blueprint.build(noise(planet, x, z), planet.random));
				// The first chunk of a world is always Minecraft's own
				var twins = new Twins();
				twins.compare(noise(world.get(), x, z), noise(planet, x, z));
				assertTrue(twins.pairs.size() > 5, "Only " + twins.pairs.size());
			}
			assertEquals(1, known(planet).size());
		}
	}

	@Test
	void columnsForStructuresAreTheSame() {
		var random = new Random(1);
		var planet = Planet.overworld(12);
		planet.generator.getBaseHeight(0, 0, Heightmap.Types.WORLD_SURFACE_WG, planet.height, planet.random);
		for (int i = 0; i < 30; i++) {
			int x = random.nextInt(20000) - 10000;
			int z = random.nextInt(20000) - 10000;
			var fresh = Planet.overworld(12);
			for (var type : List.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG)) {
				assertEquals(fresh.generator.getBaseHeight(x, z, type, fresh.height, fresh.random),
						planet.generator.getBaseHeight(x, z, type, planet.height, planet.random));
			}
		}
		noise(planet, 3, 3);
		assertEquals(2, known(planet).size());
	}

	@Test
	void forgetsTheChunkThatItComesFrom() throws InterruptedException {
		var planet = Planet.overworld(13);
		var chunk = new WeakReference<>(noise(planet, 0, 0));
		for (int i = 0; i < 50 && chunk.get() != null; i++) {
			System.gc();
			Thread.sleep(20);
		}
		assertNull(chunk.get());
		assertEquals(1, known(planet).size());
	}

	@Test
	void leavesUnknownFunctionsToMinecraft() {
		var planet = Planet.changed(router -> new NoiseRouter(router.barrierNoise(), router.fluidLevelFloodednessNoise(),
				router.fluidLevelSpreadNoise(), router.lavaNoise(), router.temperature(), router.vegetation(), router.continents(),
				router.erosion(), router.depth(), router.ridges(), router.initialDensityWithoutJaggedness(),
				DensityFunctions.add(router.finalDensity(), new SomebodyElses()), router.veinToggle(), router.veinRidged(),
				router.veinGap()), 14);
		noise(planet, 0, 0);
		var chunk = noise(planet, 1, 0);
		assertEquals(1, known(planet).size());
		assertNull(Blueprint.build(chunk, planet.random));
		assertNotNull(functions(chunk).density());
	}

	/** Not seen by anybody before. */
	private static final class SomebodyElses implements DensityFunction.SimpleFunction {
		@Override
		public double compute(FunctionContext place) {
			return 0.1;
		}

		@Override
		public double minValue() {
			return 0.1;
		}

		@Override
		public double maxValue() {
			return 0.1;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}
}
