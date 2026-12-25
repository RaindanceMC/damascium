package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.junit.jupiter.api.Test;

/** docs/proof/ground.md, theorem 1. */
class DensityBoundsTest {
	private static final int CORNERS = 6;
	private static final double[] ODD = {0, -0.0, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MIN_NORMAL, 1, -1, 64, 1e6, -1e6, 0.4F,
		1e-300};

	/** Claims more than it can keep, as functions of data packs might. */
	private record Boasting(double minValue, double maxValue) implements DensityFunction.SimpleFunction {
		@Override
		public double compute(FunctionContext context) {
			return 0;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}

	private static double number(Random random) {
		return switch (random.nextInt(6)) {
			case 0 -> ODD[random.nextInt(ODD.length)];
			case 1 -> random.nextGaussian() * Math.pow(10, random.nextInt(12) - 8);
			case 2 -> -random.nextDouble() * 1e-12;
			default -> random.nextGaussian();
		};
	}

	private static DensityFunction function(Random random, List<? extends DensityFunction> leaves, int depth) {
		if (depth == 0 || random.nextInt(8) == 0) {
			return random.nextInt(5) == 0 ? DensityFunctions.constant(number(random)) : leaves.get(random.nextInt(leaves.size()));
		}
		var a = function(random, leaves, depth - 1);
		var b = function(random, leaves, depth - 1);
		// Minecraft complains in the log about those
		boolean isApart = a.minValue() >= b.maxValue() || b.minValue() >= a.maxValue();
		return switch (random.nextInt(isApart ? 11 : 15)) {
			case 0 -> DensityFunctions.add(a, b);
			case 1 -> DensityFunctions.mul(a, b);
			case 2 -> a.abs();
			case 3 -> a.square();
			case 4 -> a.cube();
			case 5 -> a.halfNegative();
			case 6 -> a.quarterNegative();
			case 7 -> a.squeeze();
			case 8 -> a.clamp(-random.nextDouble(), random.nextDouble());
			case 9 -> DensityFunctions.add(a, DensityFunctions.constant(number(random)));
			case 10 -> DensityFunctions.rangeChoice(leaves.get(random.nextInt(leaves.size())), -1 - random.nextDouble(),
					random.nextGaussian(), a, b);
			case 11, 12 -> DensityFunctions.min(a, b);
			default -> DensityFunctions.max(a, b);
		};
	}

	@Test
	@SuppressWarnings("unchecked")
	void holdEverythingInTheCell() throws ReflectiveOperationException {
		var planet = Planet.overworld(118);
		var noise = planet.noise(planet.empty(3, 5));
		var random = new Random(118);
		var corner = NoiseChunk.NoiseInterpolator.class.getDeclaredConstructor(NoiseChunk.class, DensityFunction.class);
		var cell = NoiseChunk.CacheAllInCell.class.getDeclaredConstructor(NoiseChunk.class, DensityFunction.class);
		var cells = NoiseChunk.class.getDeclaredField("cellCaches");
		corner.setAccessible(true);
		cell.setAccessible(true);
		cells.setAccessible(true);
		var interpolators = new ArrayList<NoiseChunk.NoiseInterpolator>();
		for (int i = 0; i < CORNERS; i++) {
			interpolators.add(corner.newInstance(noise, new Boasting(-random.nextDouble() * 4, random.nextDouble() * 4)));
		}
		noise.initializeForFirstCellX();
		int narrow = 0;
		int tested = 0;
		for (int round = 0; round < 20_000; round++) {
			int y = random.nextInt(48);
			int z = random.nextInt(4);
			for (var interpolator : interpolators) {
				double scale = random.nextInt(3) == 0 ? 1e-3 : 1;
				double base = random.nextInt(3) == 0 ? 0 : number(random);
				boolean isOneSided = random.nextInt(4) == 0;
				for (int i = 0; i < 8; i++) {
					double value = random.nextInt(12) == 0 ? number(random) : base + random.nextGaussian() * scale;
					((i & 4) == 0 ? interpolator.slice0 : interpolator.slice1)[z + (i >> 1 & 1)][y + (i & 1)] = isOneSided
							? -Math.abs(value)
							: value;
				}
			}
			var function = function(random, interpolators, random.nextInt(5));
			((List<Object>) cells.get(noise)).clear();
			var values = cell.newInstance(noise, function).values;
			noise.selectCellYZ(y, z);
			var bounds = DensityBounds.of(function, noise);
			bounds.compute(y, z);
			narrow += bounds.high <= 0 || bounds.low > 0 ? 1 : 0;
			tested++;
			for (double value : values) {
				check(bounds, value, function);
			}
			// The other way to interpolate, block by block
			for (int i = 0; i < 128; i++) {
				noise.updateForY((y - 8) * 8 + (i >> 4), (i >> 4) / 8.0);
				noise.updateForX(3 * 16 + (i >> 2 & 3), (i >> 2 & 3) / 4.0);
				noise.updateForZ(5 * 16 + z * 4 + (i & 3), (i & 3) / 4.0);
				check(bounds, function.compute(noise), function);
			}
		}
		assertTrue(narrow > tested / 4, narrow + " of " + tested);
	}

	private static void check(DensityBounds bounds, double value, DensityFunction function) {
		// Written so that it is also right if the bounds are not numbers: then nobody relies on them
		assertTrue(!(value < bounds.low) && !(value > bounds.high),
				() -> value + " is not between " + bounds.low + " and " + bounds.high + " in " + function);
	}
}
