package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SharedSplineTest {
	private static final float[] SPECIAL = {0, -0F, 1, -1, 0.5F, Float.MIN_VALUE, Float.MAX_VALUE, Float.POSITIVE_INFINITY,
		Float.NEGATIVE_INFINITY, Float.NaN};

	@BeforeAll
	static void prepare() {
		Planet.prepare();
	}

	/** Some numbers in a row, and how often somebody asked. */
	private static final class Table implements DensityFunction.SimpleFunction {
		private final double[] values;
		private int asked;

		Table(Random random) {
			values = IntStream.range(0, 64).mapToDouble(i -> random.nextInt(6) == 0 ? SPECIAL[random.nextInt(SPECIAL.length)]
					: random.nextInt(3) == 0 ? random.nextInt(9) / 4F - 1 : random.nextGaussian()).toArray();
		}

		@Override
		public double compute(FunctionContext place) {
			asked++;
			return values[place.blockX()];
		}

		@Override
		public double minValue() {
			return -3;
		}

		@Override
		public double maxValue() {
			return 3;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			throw new UnsupportedOperationException();
		}
	}

	private static CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> spline(Random random, List<Table> tables,
			int depth) {
		if (depth == 0 || random.nextInt(4) == 0) {
			return new CubicSpline.Constant<>(
					random.nextInt(20) == 0 ? SPECIAL[random.nextInt(SPECIAL.length)] : (float) random.nextGaussian());
		}
		int count = 1 + random.nextInt(6);
		var locations = new float[count];
		var slopes = new float[count];
		var values = new ArrayList<CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate>>();
		float at = -1.5F;
		for (int i = 0; i < count; i++) {
			// Data packs may bring them in any order and more than once
			at = random.nextInt(30) == 0 ? (float) random.nextGaussian() : at + random.nextInt(4) / 4F;
			locations[i] = at;
			slopes[i] = random.nextBoolean() ? 0 : (float) random.nextGaussian();
			values.add(spline(random, tables, depth - 1));
		}
		var coordinate = new DensityFunctions.Spline.Coordinate(Holder.direct(tables.get(random.nextInt(tables.size()))));
		return new CubicSpline.Multipoint<>(coordinate, locations, values, slopes, -7, 8);
	}

	@Test
	void givesEveryBitOfMinecraftsSplines() {
		var random = new Random(118);
		int saved = 0;
		for (int round = 0; round < 3000; round++) {
			var tables = IntStream.rangeClosed(0, random.nextInt(5)).mapToObj(i -> new Table(random)).toList();
			var spline = new DensityFunctions.Spline(spline(random, tables, 1 + random.nextInt(4)));
			var asked = new ArrayList<DensityFunction>();
			var plan = SharedSpline.plan(spline, asked);
			var curve = plan.create(asked.toArray(DensityFunction[]::new));
			assertEquals(spline.minValue(), curve.minValue());
			assertEquals(spline.maxValue(), curve.maxValue());
			for (int x = 0; x < 64; x++) {
				var place = new DensityFunction.SinglePointContext(x, 0, 0);
				tables.forEach(table -> table.asked = 0);
				double expected = spline.compute(place);
				int before = tables.stream().mapToInt(table -> table.asked).sum();
				tables.forEach(table -> table.asked = 0);
				assertEquals(Double.doubleToLongBits(expected), Double.doubleToLongBits(curve.compute(place)),
						"round " + round + " at " + x);
				assertTrue(tables.stream().allMatch(table -> table.asked <= 1));
				saved += before - tables.stream().mapToInt(table -> table.asked).sum();
			}
		}
		assertTrue(saved > 100_000, "Only saved " + saved);
	}

	@Test
	void refusesWhatItCannotCount() {
		var random = new Random(1);
		var parts = new ArrayList<CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate>>();
		var locations = new float[65];
		for (int i = 0; i < 65; i++) {
			locations[i] = i;
			parts.add(new CubicSpline.Multipoint<>(new DensityFunctions.Spline.Coordinate(Holder.direct(new Table(random))), new float[1],
					List.of(new CubicSpline.Constant<>(1)), new float[1], 0, 1));
		}
		var spline = new CubicSpline.Multipoint<>(new DensityFunctions.Spline.Coordinate(Holder.direct(new Table(random))), locations,
				parts, new float[65], 0, 1);
		assertNull(SharedSpline.plan(new DensityFunctions.Spline(spline), new ArrayList<>()));
	}
}
