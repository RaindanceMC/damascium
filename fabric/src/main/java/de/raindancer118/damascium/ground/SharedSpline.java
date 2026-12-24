package de.raindancer118.damascium.ground;

import java.util.Arrays;
import java.util.List;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/** A spline of splines whose shape all chunks share. Each of them only brings its own coordinates. docs/proof/ground.md, theorem 10. */
final class SharedSpline implements DensityFunction {
	private static final int MOST = Long.SIZE;

	/** A spline, or a number if it has no parts. */
	private record Shape(int coordinate, float[] locations, float[] slopes, Shape[] parts, float value) {}

	/** What stays when the chunk is gone. */
	record Plan(Shape shape, double low, double high) {
		SharedSpline with(DensityFunction[] coordinates) {
			return new SharedSpline(this, coordinates);
		}
	}

	private final Plan plan;
	private final DensityFunction[] coordinates;
	private final float[] found;
	/** One bit for each coordinate that is known at this place. */
	private long known;

	private SharedSpline(Plan plan, DensityFunction[] coordinates) {
		this.plan = plan;
		this.coordinates = coordinates;
		found = new float[coordinates.length];
	}

	/**
	 * @param coordinates gets those that the spline asks for, in the order in which Minecraft comes across them
	 * @return null if it has parts that are not Minecraft's
	 */
	static Plan plan(DensityFunctions.Spline spline, List<DensityFunction> coordinates) {
		var shape = shape(spline.spline(), coordinates);
		return shape == null || coordinates.size() > MOST ? null : new Plan(shape, spline.minValue(), spline.maxValue());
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
		known = 0;
		return at(plan.shape, place);
	}

	private float at(Shape shape, FunctionContext place) {
		if (shape.parts == null) {
			return shape.value;
		}
		float where = coordinate(shape.coordinate, place);
		var locations = shape.locations;
		int next = next(locations, where);
		if (next == 0 || next == locations.length) {
			int end = Math.max(next - 1, 0);
			float value = at(shape.parts[end], place);
			float slope = shape.slopes[end];
			return slope == 0 ? value : value + slope * (where - locations[end]);
		}
		float from = locations[next - 1];
		float wide = locations[next] - from;
		float t = (where - from) / wide;
		float a = at(shape.parts[next - 1], place);
		float b = at(shape.parts[next], place);
		float rise = b - a;
		return Mth.lerp(t, a, b) + t * (1 - t) * Mth.lerp(t, shape.slopes[next - 1] * wide - rise, -shape.slopes[next] * wide + rise);
	}

	/** Goes the same way as Minecraft's search, because nobody promises that they are in order. */
	private static int next(float[] locations, float where) {
		int first = 0;
		int left = locations.length;
		while (left > 0) {
			int half = left / 2;
			if (where < locations[first + half]) {
				left = half;
			} else {
				first += half + 1;
				left -= half + 1;
			}
		}
		return first;
	}

	private float coordinate(int index, FunctionContext place) {
		if ((known & 1L << index) == 0) {
			found[index] = (float) coordinates[index].compute(place);
			known |= 1L << index;
		}
		return found[index];
	}

	@Override
	public void fillArray(double[] values, ContextProvider places) {
		places.fillAllDirectly(values, this);
	}

	@Override
	public DensityFunction mapAll(Visitor visitor) {
		return visitor
				.apply(plan.with(Arrays.stream(coordinates).map(coordinate -> coordinate.mapAll(visitor)).toArray(DensityFunction[]::new)));
	}

	@Override
	public double minValue() {
		return plan.low;
	}

	@Override
	public double maxValue() {
		return plan.high;
	}

	@Override
	public KeyDispatchDataCodec<? extends DensityFunction> codec() {
		return DensityFunctions.Spline.CODEC;
	}
}
