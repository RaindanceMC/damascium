package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ground.Blueprint.FunctionBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

/**
 * Goes through all functions that Minecraft has built for a chunk and writes a {@link Blueprint}. Functions with a memory of their own, and
 * those above them, have to be built again for every chunk. All others are shared. The builders must not hold on to anything that belongs
 * to the chunk, or it would never be thrown away.
 */
final class BlueprintRecorder {
	private final NoiseChunk chunk;
	/** Each function after its inputs, with its builder. Null instead of a builder if all chunks share the function. */
	private final List<DensityFunction> functions = new ArrayList<>();
	private final List<FunctionBuilder> builders = new ArrayList<>();
	private final IdentityHashMap<DensityFunction, Integer> indices = new IdentityHashMap<>();
	private boolean isComplete = true;

	BlueprintRecorder(NoiseChunk chunk) {
		this.chunk = chunk;
	}

	/**
	 * @param router from which Minecraft has built the functions
	 * @return a blueprint, without builders if there is a function that is not Minecraft's
	 */
	Blueprint record(NoiseRouter router, Blueprint.Functions built) {
		var all = built.router();
		int[] results = Stream.of(all.barrierNoise(), all.fluidLevelFloodednessNoise(), all.fluidLevelSpreadNoise(), all.lavaNoise(),
				all.temperature(), all.vegetation(), all.continents(), all.erosion(), all.depth(), all.ridges(),
				all.initialDensityWithoutJaggedness(), all.finalDensity(), all.veinToggle(), all.veinRidged(), all.veinGap(),
				built.density()).mapToInt(this::add).toArray();
		// The chunk visits its caches in the order in which they were built
		isComplete &= isInOrder(chunk.interpolators, NoiseChunk.NoiseInterpolator.class)
				&& isInOrder(chunk.cellCaches, NoiseChunk.CacheAllInCell.class);
		if (!isComplete) {
			return new Blueprint(router, chunk.beardifier, null, null, null);
		}
		var shared = new DensityFunction[functions.size()];
		for (int i = 0; i < shared.length; i++) {
			shared[i] = builders.get(i) == null ? functions.get(i) : null;
		}
		return new Blueprint(router, chunk.beardifier, shared, builders.toArray(FunctionBuilder[]::new), results);
	}

	private boolean isInOrder(List<?> expected, Class<?> type) {
		return functions.stream().filter(type::isInstance).toList().equals(expected);
	}

	/** @return the index of the function */
	private int add(DensityFunction function) {
		var known = indices.get(function);
		if (known != null) {
			return known;
		}
		// Adds the inputs, so the function comes behind them
		var builder = builderFor(function);
		functions.add(function);
		builders.add(builder);
		indices.put(function, functions.size() - 1);
		return functions.size() - 1;
	}

	/** @return null if all chunks can share the function */
	private FunctionBuilder builderFor(DensityFunction function) {
		if (function == chunk.beardifier) {
			return (chunk, built) -> chunk.beardifier;
		}
		return switch (function) {
			case NoiseChunk.NoiseInterpolator cache -> cache(cache.wrapped(), (chunk, input) -> chunk.new NoiseInterpolator(input));
			case NoiseChunk.FlatCache cache -> cache(cache.wrapped(), (chunk, input) -> chunk.new FlatCache(input, true));
			case NoiseChunk.Cache2D cache -> cache(cache.wrapped(), (chunk, input) -> new NoiseChunk.Cache2D(input));
			case NoiseChunk.CacheOnce cache -> cache(cache.wrapped(), (chunk, input) -> chunk.new CacheOnce(input));
			case NoiseChunk.CacheAllInCell cache -> cache(cache.wrapped(), (chunk, input) -> chunk.new CacheAllInCell(input));
			case ColumnCache cache -> columnCache(cache.original());
			case DensityFunctions.Spline spline -> spline(spline);
			case DensityFunctions.MulOrAdd(var type, var input, var min, var max, var argument) ->
				unary(input, built -> new DensityFunctions.MulOrAdd(type, built, min, max, argument));
			case DensityFunctions.Mapped(var type, var input, var min, var max) ->
				unary(input, built -> new DensityFunctions.Mapped(type, built, min, max));
			case DensityFunctions.Clamp(var input, var min, var max) -> unary(input, built -> new DensityFunctions.Clamp(built, min, max));
			case DensityFunctions.BlendDensity(var input) -> unary(input, DensityFunctions.BlendDensity::new);
			case DensityFunctions.WeirdScaledSampler(var input, var noise, var rarity) ->
				unary(input, built -> new DensityFunctions.WeirdScaledSampler(built, noise, rarity));
			case DensityFunctions.Ap2(var type, var first, var second, var min, var max) -> {
				int a = add(first);
				int b = add(second);
				yield areShared(a, b) ? null : (chunk, built) -> new DensityFunctions.Ap2(type, built[a], built[b], min, max);
			}
			case DensityFunctions.RangeChoice(var input, var min, var max, var whenInRange, var whenOutOfRange) -> {
				int asked = add(input);
				int inside = add(whenInRange);
				int outside = add(whenOutOfRange);
				yield areShared(asked, inside, outside) ? null
						: (chunk, built) -> new DensityFunctions.RangeChoice(built[asked], min, max, built[inside], built[outside]);
			}
			case DensityFunctions.ShiftedNoise(var shiftX, var shiftY, var shiftZ, var scale, var scaleY, var noise) -> {
				int x = add(shiftX);
				int y = add(shiftY);
				int z = add(shiftZ);
				yield areShared(x, y, z) ? null
						: (chunk, built) -> new DensityFunctions.ShiftedNoise(built[x], built[y], built[z], scale, scaleY, noise);
			}
			default -> hasNoInputs(function) ? null : unknown();
		};
	}

	/** Noises, constants and gradients have neither inputs nor a memory. */
	private static boolean hasNoInputs(DensityFunction function) {
		return switch (function) {
			case DensityFunctions.Constant constant -> true;
			case DensityFunctions.Noise noise -> true;
			case DensityFunctions.Shift shift -> true;
			case DensityFunctions.ShiftA shift -> true;
			case DensityFunctions.ShiftB shift -> true;
			case DensityFunctions.YClampedGradient gradient -> true;
			case DensityFunctions.EndIslandDensityFunction islands -> true;
			case DensityFunctions.BlendAlpha alpha -> true;
			case DensityFunctions.BlendOffset offset -> true;
			case BlendedNoise noise -> noise.getClass() == BlendedNoise.class;
			default -> false;
		};
	}

	/** Caches belong to one chunk, whatever is in them. */
	private FunctionBuilder cache(DensityFunction input, BiFunction<NoiseChunk, DensityFunction, DensityFunction> build) {
		int index = add(input);
		return (chunk, built) -> build.apply(chunk, built[index]);
	}

	/** @param build makes the same function with another input */
	private FunctionBuilder unary(DensityFunction input, UnaryOperator<DensityFunction> build) {
		int index = add(input);
		return areShared(index) ? null : (chunk, built) -> build.apply(built[index]);
	}

	private FunctionBuilder columnCache(DensityFunction original) {
		if (original instanceof DensityFunctions.WeirdScaledSampler(var input, var noise, var rarity)) {
			return cache(input, (chunk, built) -> ColumnCache.of(new DensityFunctions.WeirdScaledSampler(built, noise, rarity)));
		}
		return (chunk, built) -> ColumnCache.of(original);
	}

	private FunctionBuilder spline(DensityFunctions.Spline spline) {
		var inputs = new ArrayList<DensityFunction>();
		var plan = SharedSpline.plan(spline, inputs);
		if (plan == null) {
			return unknown();
		}
		int[] coordinateIndices = inputs.stream().mapToInt(this::add).toArray();
		return (chunk, built) -> {
			var coordinates = new DensityFunction[coordinateIndices.length];
			Arrays.setAll(coordinates, i -> built[coordinateIndices[i]]);
			return plan.create(coordinates);
		};
	}

	private FunctionBuilder unknown() {
		isComplete = false;
		return null;
	}

	private boolean areShared(int... indices) {
		return Arrays.stream(indices).allMatch(index -> builders.get(index) == null);
	}
}
