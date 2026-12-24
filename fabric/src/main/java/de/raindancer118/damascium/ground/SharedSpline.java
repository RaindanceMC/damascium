package de.raindancer118.damascium.ground;

import java.util.Arrays;
import java.util.List;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/**
 * A spline of splines whose {@link Shape} all chunks share. Each chunk only brings its own coordinates, and every coordinate is computed at
 * most once per place, however many of the splines ask for it. Used by one thread at a time. Theorem 10 of docs/proof/ground.md.
 */
final class SharedSpline implements DensityFunction {
	/** One for each bit of {@link #knownBits}. */
	private static final int MAX_COORDINATES = Long.SIZE;

	/**
	 * A spline, or a constant if it has no parts.
	 *
	 * @param coordinate its index among those of the whole spline
	 * @param value of the constant
	 */
	private record Shape(int coordinate, float[] locations, float[] slopes, Shape[] parts, float value) {}

	/** Everything that does not belong to a chunk. */
	record Plan(Shape shape, double min, double max) {
		SharedSpline create(DensityFunction[] coordinates) {
			return new SharedSpline(this, coordinates);
		}
	}

	private final Plan plan;
	private final DensityFunction[] coordinates;
	/** The values of the coordinates at the current place, as far as {@link #knownBits} says so. */
	private final float[] coordinateValues;
	private long knownBits;

	private SharedSpline(Plan plan, DensityFunction[] coordinates) {
		this.plan = plan;
		this.coordinates = coordinates;
		coordinateValues = new float[coordinates.length];
	}

	/**
	 * @param coordinates gets the functions that the spline asks for, in the order in which Minecraft comes across them
	 * @return null if it has parts that are not Minecraft's
	 */
	static Plan plan(DensityFunctions.Spline spline, List<DensityFunction> coordinates) {
		var shape = shape(spline.spline(), coordinates);
		return shape == null || coordinates.size() > MAX_COORDINATES ? null : new Plan(shape, spline.minValue(), spline.maxValue());
	}

	private static Shape shape(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> spline,
			List<DensityFunction> coordinates) {
		return switch (spline) {
			case CubicSpline.Constant<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> constant ->
				new Shape(0, null, null, null, constant.value());
			case CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> points -> {
				int coordinate = index(points.coordinate().function().value(), coordinates);
				var parts = points.values().stream().map(part -> shape(part, coordinates)).toArray(Shape[]::new);
				yield Arrays.asList(parts).contains(null) ? null
						: new Shape(coordinate, points.locations(), points.derivatives(), parts, 0);
			}
			default -> null;
		};
	}

	/** Adds the function if it is not there. Compares by identity, because equal functions can have different caches. */
	private static int index(DensityFunction function, List<DensityFunction> functions) {
		for (int i = 0; i < functions.size(); i++) {
			if (functions.get(i) == function) {
				return i;
			}
		}
		functions.add(function);
		return functions.size() - 1;
	}

	@Override
	public double compute(FunctionContext place) {
		knownBits = 0;
		return evaluate(plan.shape, place);
	}

	private float evaluate(Shape shape, FunctionContext place) {
		if (shape.parts == null) {
			return shape.value;
		}
		float coordinate = coordinateValue(shape.coordinate, place);
		var locations = shape.locations;
		int next = firstGreater(locations, coordinate);
		if (next == 0 || next == locations.length) {
			// Before the first point or behind the last one it goes on in a straight line
			int end = Math.max(next - 1, 0);
			float value = evaluate(shape.parts[end], place);
			float slope = shape.slopes[end];
			return slope == 0 ? value : value + slope * (coordinate - locations[end]);
		}
		float start = locations[next - 1];
		float width = locations[next] - start;
		float t = (coordinate - start) / width;
		float a = evaluate(shape.parts[next - 1], place);
		float b = evaluate(shape.parts[next], place);
		float rise = b - a;
		return Mth.lerp(t, a, b) + t * (1 - t) * Mth.lerp(t, shape.slopes[next - 1] * width - rise, -shape.slopes[next] * width + rise);
	}

	/** Takes the same steps as Minecraft's binary search, because nothing guarantees that the locations are in order. */
	private static int firstGreater(float[] locations, float coordinate) {
		int first = 0;
		int left = locations.length;
		while (left > 0) {
			int half = left / 2;
			if (coordinate < locations[first + half]) {
				left = half;
			} else {
				first += half + 1;
				left -= half + 1;
			}
		}
		return first;
	}

	private float coordinateValue(int index, FunctionContext place) {
		if ((knownBits & 1L << index) == 0) {
			coordinateValues[index] = (float) coordinates[index].compute(place);
			knownBits |= 1L << index;
		}
		return coordinateValues[index];
	}

	@Override
	public void fillArray(double[] values, ContextProvider places) {
		places.fillAllDirectly(values, this);
	}

	@Override
	public DensityFunction mapAll(Visitor visitor) {
		var mapped = Arrays.stream(coordinates).map(coordinate -> coordinate.mapAll(visitor)).toArray(DensityFunction[]::new);
		return visitor.apply(plan.create(mapped));
	}

	@Override
	public double minValue() {
		return plan.min;
	}

	@Override
	public double maxValue() {
		return plan.max;
	}

	@Override
	public KeyDispatchDataCodec<? extends DensityFunction> codec() {
		return DensityFunctions.Spline.CODEC;
	}
}
