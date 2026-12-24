package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.util.CubicSpline;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

/**
 * What Minecraft has built for one chunk, to build the same for the others without searching for it again. docs/proof/ground.md, theorem
 * 10.
 */
public final class Blueprint {
	/** Something that keeps them as long as the world is there. */
	public interface Owner {
		List<Blueprint> damascium$blueprints();

		void damascium$blueprints(List<Blueprint> blueprints);
	}

	/** @param density what decides between stone and air, the others are what Minecraft names them */
	public record Functions(NoiseRouter router, DensityFunction density) {}

	/** Builds one function from those before it. */
	private interface Part {
		DensityFunction build(NoiseChunk chunk, DensityFunction[] built);
	}

	private static final boolean MINECRAFTS = NoiseFill.MINECRAFTS && Stream
			.of(RandomState.class, NoiseRouter.class, NoiseChunk.FlatCache.class, DensityFunction.class, DensityFunctions.class,
					DensityFunctions.TwoArgumentSimpleFunction.class, DensityFunctions.Marker.class, DensityFunctions.ShiftedNoise.class,
					DensityFunctions.BlendDensity.class, DensityFunctions.WeirdScaledSampler.class, DensityFunctions.Spline.class,
					DensityFunctions.Spline.Coordinate.class, CubicSpline.class, CubicSpline.Multipoint.class, CubicSpline.Constant.class)
			.noneMatch(ForeignMixins::isIn);
	/** One with structures around, one without, and nobody should be able to fill the memory with more. */
	private static final int MOST = 4;

	private final NoiseRouter router;
	private final double low;
	private final double high;
	/** Those that are the same for every chunk. */
	private final DensityFunction[] shared;
	/** Builds the others, in the order in which Minecraft builds them. Null if there is something in them that is not Minecraft's. */
	private final Part[] parts;
	private final int[] results;

	private Blueprint(NoiseRouter router, DensityFunction structures, DensityFunction[] shared, Part[] parts, int[] results) {
		this.router = router;
		low = structures.minValue();
		high = structures.maxValue();
		this.shared = shared;
		this.parts = parts;
		this.results = results;
	}

	/** @return the functions of this chunk, or null if Minecraft has to build them */
	public static Functions build(NoiseChunk chunk, RandomState world) {
		var blueprint = chunk.blender == Blender.empty() ? find(world, chunk.beardifier) : null;
		return blueprint == null || blueprint.parts == null ? null : blueprint.build(chunk);
	}

	private static Blueprint find(RandomState world, DensityFunction structures) {
		for (var blueprint : ((Owner) (Object) world).damascium$blueprints()) {
			if (blueprint.router == world.router() && blueprint.low == structures.minValue() && blueprint.high == structures.maxValue()) {
				return blueprint;
			}
		}
		return null;
	}

	/** Remembers what Minecraft has built. */
	public static void keep(NoiseChunk chunk, RandomState world, Functions functions) {
		var owner = (Owner) (Object) world;
		var known = owner.damascium$blueprints();
		if (MINECRAFTS && chunk.blender == Blender.empty() && known.size() < MOST && find(world, chunk.beardifier) == null) {
			owner.damascium$blueprints(Stream.concat(known.stream(), Stream.of(new Walk(chunk).of(world.router(), functions))).toList());
		}
	}

	/** Minecraft goes through the functions for the biomes once more and finds what it has already built. */
	public static DensityFunction again(DensityFunction function, NoiseRouter router, NoiseRouter built) {
		if (!MINECRAFTS) {
			return null;
		}
		return function == router.temperature() ? built.temperature()
				: function == router.vegetation() ? built.vegetation()
						: function == router.continents() ? built.continents()
								: function == router.erosion() ? built.erosion()
										: function == router.depth() ? built.depth()
												: function == router.ridges() ? built.ridges()
														: null;
	}

	private Functions build(NoiseChunk chunk) {
		var built = shared.clone();
		for (int i = 0; i < parts.length; i++) {
			if (parts[i] != null) {
				built[i] = parts[i].build(chunk, built);
			}
		}
		return new Functions(new NoiseRouter(built[results[0]], built[results[1]], built[results[2]], built[results[3]], built[results[4]],
				built[results[5]], built[results[6]], built[results[7]], built[results[8]], built[results[9]], built[results[10]],
				built[results[11]], built[results[12]], built[results[13]], built[results[14]]), built[results[15]]);
	}

	/**
	 * Through everything that Minecraft has built for a chunk. The parts must not remember any of it, or the chunk would never be thrown
	 * away.
	 */
	private static final class Walk {
		private final NoiseChunk chunk;
		private final IdentityHashMap<DensityFunction, Integer> places = new IdentityHashMap<>();
		private final List<DensityFunction> functions = new ArrayList<>();
		private final List<Part> parts = new ArrayList<>();
		private boolean isKnown = true;

		Walk(NoiseChunk chunk) {
			this.chunk = chunk;
		}

		Blueprint of(NoiseRouter router, Functions built) {
			var all = built.router;
			int[] results = Stream.of(all.barrierNoise(), all.fluidLevelFloodednessNoise(), all.fluidLevelSpreadNoise(), all.lavaNoise(),
					all.temperature(), all.vegetation(), all.continents(), all.erosion(), all.depth(), all.ridges(),
					all.initialDensityWithoutJaggedness(), all.finalDensity(), all.veinToggle(), all.veinRidged(), all.veinGap(),
					built.density).mapToInt(this::add).toArray();
			// The chunk visits these in the order in which they were built
			isKnown &= isInOrder(chunk.interpolators, NoiseChunk.NoiseInterpolator.class)
					&& isInOrder(chunk.cellCaches, NoiseChunk.CacheAllInCell.class);
			if (!isKnown) {
				return new Blueprint(router, chunk.beardifier, null, null, null);
			}
			var shared = new DensityFunction[functions.size()];
			for (int i = 0; i < shared.length; i++) {
				shared[i] = parts.get(i) == null ? functions.get(i) : null;
			}
			return new Blueprint(router, chunk.beardifier, shared, parts.toArray(Part[]::new), results);
		}

		private boolean isInOrder(List<?> expected, Class<?> type) {
			return functions.stream().filter(type::isInstance).toList().equals(expected);
		}

		private int add(DensityFunction function) {
			var before = places.get(function);
			if (before != null) {
				return before;
			}
			var part = part(function);
			functions.add(function);
			parts.add(part);
			places.put(function, functions.size() - 1);
			return functions.size() - 1;
		}

		/** @return null if all chunks can use the same */
		private Part part(DensityFunction function) {
			if (function == chunk.beardifier) {
				return (chunk, built) -> chunk.beardifier;
			}
			return switch (function) {
				case NoiseChunk.NoiseInterpolator it -> {
					int inside = add(it.wrapped());
					yield (chunk, built) -> chunk.new NoiseInterpolator(built[inside]);
				}
				case NoiseChunk.FlatCache it -> {
					int inside = add(it.wrapped());
					yield (chunk, built) -> chunk.new FlatCache(built[inside], true);
				}
				case NoiseChunk.Cache2D it -> {
					int inside = add(it.wrapped());
					yield (chunk, built) -> new NoiseChunk.Cache2D(built[inside]);
				}
				case NoiseChunk.CacheOnce it -> {
					int inside = add(it.wrapped());
					yield (chunk, built) -> chunk.new CacheOnce(built[inside]);
				}
				case NoiseChunk.CacheAllInCell it -> {
					int inside = add(it.wrapped());
					yield (chunk, built) -> chunk.new CacheAllInCell(built[inside]);
				}
				case ColumnCache it -> upwards(it.original());
				case DensityFunctions.Spline it -> spline(it);
				case DensityFunctions.Ap2(var type, var first, var second, var low, var high) -> {
					int a = add(first);
					int b = add(second);
					yield isShared(a, b) ? null : (chunk, built) -> new DensityFunctions.Ap2(type, built[a], built[b], low, high);
				}
				case DensityFunctions.MulOrAdd(var type, var input, var low, var high, var by) -> {
					int inside = add(input);
					yield isShared(inside) ? null : (chunk, built) -> new DensityFunctions.MulOrAdd(type, built[inside], low, high, by);
				}
				case DensityFunctions.Mapped(var type, var input, var low, var high) -> {
					int inside = add(input);
					yield isShared(inside) ? null : (chunk, built) -> new DensityFunctions.Mapped(type, built[inside], low, high);
				}
				case DensityFunctions.Clamp(var input, var low, var high) -> {
					int inside = add(input);
					yield isShared(inside) ? null : (chunk, built) -> new DensityFunctions.Clamp(built[inside], low, high);
				}
				case DensityFunctions.BlendDensity(var input) -> {
					int inside = add(input);
					yield isShared(inside) ? null : (chunk, built) -> new DensityFunctions.BlendDensity(built[inside]);
				}
				case DensityFunctions.RangeChoice(var input, var from, var to, var within, var without) -> {
					int asked = add(input);
					int inside = add(within);
					int outside = add(without);
					yield isShared(asked, inside, outside) ? null
							: (chunk, built) -> new DensityFunctions.RangeChoice(built[asked], from, to, built[inside], built[outside]);
				}
				case DensityFunctions.ShiftedNoise(var alongX, var alongY, var alongZ, var scale, var scaleY, var noise) -> {
					int x = add(alongX);
					int y = add(alongY);
					int z = add(alongZ);
					yield isShared(x, y, z) ? null
							: (chunk, built) -> new DensityFunctions.ShiftedNoise(built[x], built[y], built[z], scale, scaleY, noise);
				}
				case DensityFunctions.WeirdScaledSampler(var input, var noise, var rarity) -> {
					int inside = add(input);
					yield isShared(inside) ? null : (chunk, built) -> new DensityFunctions.WeirdScaledSampler(built[inside], noise, rarity);
				}
				case DensityFunctions.Constant it -> null;
				case DensityFunctions.Noise it -> null;
				case DensityFunctions.Shift it -> null;
				case DensityFunctions.ShiftA it -> null;
				case DensityFunctions.ShiftB it -> null;
				case DensityFunctions.YClampedGradient it -> null;
				case DensityFunctions.EndIslandDensityFunction it -> null;
				case DensityFunctions.BlendAlpha it -> null;
				case DensityFunctions.BlendOffset it -> null;
				case BlendedNoise it when it.getClass() == BlendedNoise.class -> null;
				default -> unknown();
			};
		}

		private Part upwards(DensityFunction original) {
			if (original instanceof DensityFunctions.WeirdScaledSampler(var input, var noise, var rarity)) {
				int inside = add(input);
				return (chunk, built) -> ColumnCache.of(new DensityFunctions.WeirdScaledSampler(built[inside], noise, rarity));
			}
			return (chunk, built) -> ColumnCache.of(original);
		}

		private Part spline(DensityFunctions.Spline spline) {
			var asked = new ArrayList<DensityFunction>();
			var plan = SharedSpline.plan(spline, asked);
			if (plan == null) {
				return unknown();
			}
			int[] places = asked.stream().mapToInt(this::add).toArray();
			return (chunk, built) -> {
				var coordinates = new DensityFunction[places.length];
				Arrays.setAll(coordinates, i -> built[places[i]]);
				return plan.with(coordinates);
			};
		}

		private Part unknown() {
			isKnown = false;
			return null;
		}

		private boolean isShared(int... functions) {
			return Arrays.stream(functions).allMatch(function -> parts.get(function) == null);
		}
	}
}
