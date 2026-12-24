package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.OreVeinifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** docs/proof/ground.md, theorems 2 and 3, against Minecraft's own aquifer and veins. */
class AirHeightsTest {
	private static final int SEA = 63;
	private static final int FAR_BELOW = -60_000;

	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	@Test
	void isAirForMinecraftToo() throws ReflectiveOperationException {
		var planet = Planet.overworld(118);
		var random = new Random(118);
		var chunk = planet.empty(-4, 9);
		var aquifer = (Aquifer.NoiseBasedAquifer) planet.noise(chunk).aquifer();
		var cache = Aquifer.NoiseBasedAquifer.class.getDeclaredField("aquiferCache");
		cache.setAccessible(true);
		var levels = (Aquifer.FluidStatus[]) cache.get(aquifer);
		Aquifer.FluidPicker fluids = (x, y, z) -> new Aquifer.FluidStatus(y < -54 ? -54 : SEA,
				(y < -54 ? Blocks.LAVA : Blocks.WATER).defaultBlockState());
		int layers = levels.length / 9;
		int air = 0;
		int nearly = 0;
		for (int round = 0; round < 4000; round++) {
			int around = 60 + random.nextInt(60);
			int spread = random.nextInt(9);
			for (int layer = 0; layer < layers; layer++) {
				boolean isEven = random.nextInt(3) == 0;
				int even = around + random.nextInt(spread + 1);
				for (int i = 0; i < 9; i++) {
					int level = isEven ? even : random.nextInt(5) == 0 ? FAR_BELOW : around + random.nextInt(spread + 1);
					var fluid = random.nextInt(4) == 0 ? Blocks.LAVA : Blocks.WATER;
					levels[layer * 9 + i] = new Aquifer.FluidStatus(level, fluid.defaultBlockState());
					int gridX = -5 + i % 3;
					int gridZ = 8 + i / 3;
					int gridY = layer + Math.floorDiv(-64, 12) - 1;
					assertEquals(layer * 9 + i, aquifer.getIndex(gridX, gridY, gridZ));
					aquifer.aquiferLocationCache[layer * 9 + i] = BlockPos.asLong(gridX * 16 + random.nextInt(10),
							gridY * 12 + random.nextInt(9), gridZ * 16 + random.nextInt(10));
				}
			}
			var rule = new AirHeights(aquifer, fluids, -64, 144, -64, 384);
			for (int y = around - 3; y < around + spread + 9; y++) {
				if (!rule.isAirAt(y)) {
					nearly++;
					continue;
				}
				air++;
				for (int i = 0; i < 12; i++) {
					var block = new DensityFunction.SinglePointContext(-64 + random.nextInt(16), y, 144 + random.nextInt(16));
					double density = switch (random.nextInt(4)) {
						case 0 -> 0;
						case 1 -> -0.0;
						case 2 -> -Double.MIN_VALUE;
						default -> -random.nextDouble();
					};
					assertSame(Blocks.AIR.defaultBlockState(), aquifer.computeSubstance(block, density));
				}
			}
		}
		assertTrue(air > 5000 && nearly > 5000, air + " and " + nearly);
	}

	@Test
	void knowsWhereVeinsAre() throws ReflectiveOperationException {
		int from = Integer.MAX_VALUE;
		int to = Integer.MIN_VALUE;
		for (var type : Class.forName(OreVeinifier.class.getName() + "$VeinType").getEnumConstants()) {
			var minY = type.getClass().getDeclaredField("minY");
			var maxY = type.getClass().getDeclaredField("maxY");
			minY.setAccessible(true);
			maxY.setAccessible(true);
			from = Math.min(from, minY.getInt(type));
			to = Math.max(to, maxY.getInt(type));
		}
		var threshold = OreVeinifier.class.getDeclaredField("VEININESS_THRESHOLD");
		threshold.setAccessible(true);
		assertEquals(NoiseFill.VEINS_MIN_Y, from);
		assertEquals(NoiseFill.VEINS_MAX_Y, to);
		assertEquals(NoiseFill.VEIN_THRESHOLD, threshold.getFloat(null));
	}
}
