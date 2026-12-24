package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.util.CubicSpline;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * The plan of the graph of density functions that Minecraft has built for one chunk. Other chunks of the world build the same graph from
 * it, without going through some thousand functions and comparing each one with all others. Written by {@link BlueprintRecorder}. Theorem
 * 10 of docs/proof/ground.md.
 */
public final class Blueprint {
	/** Implemented by {@code RandomState}, which lives as long as the world. */
	public interface Owner {
		List<Blueprint> damascium$blueprints();

		void damascium$setBlueprints(List<Blueprint> blueprints);
	}

	/**
	 * Everything that a chunk computes with.
	 *
	 * @param density decides between stone and air, together with the structures around the chunk
	 */
	public record Functions(NoiseRouter router, DensityFunction density) {}

	/** Builds one function of a chunk. */
	interface FunctionBuilder {
		/** @param built all functions that come before this one */
		DensityFunction build(NoiseChunk chunk, DensityFunction[] built);
	}

	private static final boolean IS_UNCHANGED = NoiseFill.IS_UNCHANGED && Stream
			.of(RandomState.class, NoiseRouter.class, NoiseChunk.FlatCache.class, DensityFunction.class, DensityFunctions.class,
					DensityFunctions.TwoArgumentSimpleFunction.class, DensityFunctions.Marker.class, DensityFunctions.ShiftedNoise.class,
					DensityFunctions.BlendDensity.class, DensityFunctions.WeirdScaledSampler.class, DensityFunctions.Spline.class,
					DensityFunctions.Spline.Coordinate.class, CubicSpline.class, CubicSpline.Multipoint.class, CubicSpline.Constant.class)
			.noneMatch(ForeignMixins::isIn);
	/** One with structures around and one without. More would mean that something is wrong, and must not fill the memory. */
	private static final int MAX_PER_WORLD = 4;

	private final NoiseRouter router;
	/** The limits that the ground around structures has. */
	private final double minStructures;
	private final double maxStructures;
	/** The functions that are the same for every chunk. Null where a builder makes them. */
	private final DensityFunction[] shared;
	/** Makes the others, in the order in which Minecraft does. The whole array is null if there is a function that is not Minecraft's. */
	private final FunctionBuilder[] builders;
	/** Where the functions of the router are, in the order of its parameters, and the density behind them. */
	private final int[] results;

	/** @param structures the ground around structures of the chunk that this was made from */
	Blueprint(NoiseRouter router, DensityFunction structures, DensityFunction[] shared, FunctionBuilder[] builders, int[] results) {
		this.router = router;
		minStructures = structures.minValue();
		maxStructures = structures.maxValue();
		this.shared = shared;
		this.builders = builders;
		this.results = results;
	}

	/** @return the functions of this chunk, or null if Minecraft has to build them */
	public static Functions build(NoiseChunk chunk, RandomState world) {
		var blueprint = chunk.blender == Blender.empty() ? find(world, chunk.beardifier) : null;
		return blueprint == null || blueprint.builders == null ? null : blueprint.build(chunk);
	}

	private static Blueprint find(RandomState world, DensityFunction structures) {
		for (var blueprint : ((Owner) (Object) world).damascium$blueprints()) {
			if (blueprint.router == world.router() && blueprint.minStructures == structures.minValue()
					&& blueprint.maxStructures == structures.maxValue()) {
				return blueprint;
			}
		}
		return null;
	}

	/** Makes a blueprint from the functions that Minecraft has built for this chunk, unless there is one already. */
	public static void remember(NoiseChunk chunk, RandomState world, Functions functions) {
		var owner = (Owner) (Object) world;
		var known = owner.damascium$blueprints();
		if (IS_UNCHANGED && chunk.blender == Blender.empty() && known.size() < MAX_PER_WORLD && find(world, chunk.beardifier) == null) {
			var blueprint = new BlueprintRecorder(chunk).record(world.router(), functions);
			owner.damascium$setBlueprints(Stream.concat(known.stream(), Stream.of(blueprint)).toList());
		}
	}

	/**
	 * Minecraft builds the functions for the climate a second time, which only finds what it has built before.
	 *
	 * @param function one of {@code router}
	 * @param built what has been built from that router for this chunk
	 * @return the function in {@code built}, or null if it is not one for the climate
	 */
	public static DensityFunction alreadyBuilt(DensityFunction function, NoiseRouter router, NoiseRouter built) {
		if (!IS_UNCHANGED) {
			return null;
		}
		if (function == router.temperature()) {
			return built.temperature();
		}
		if (function == router.vegetation()) {
			return built.vegetation();
		}
		if (function == router.continents()) {
			return built.continents();
		}
		if (function == router.erosion()) {
			return built.erosion();
		}
		if (function == router.depth()) {
			return built.depth();
		}
		return function == router.ridges() ? built.ridges() : null;
	}

	private Functions build(NoiseChunk chunk) {
		var built = shared.clone();
		for (int i = 0; i < builders.length; i++) {
			if (builders[i] != null) {
				built[i] = builders[i].build(chunk, built);
			}
		}
		return new Functions(new NoiseRouter(built[results[0]], built[results[1]], built[results[2]], built[results[3]], built[results[4]],
				built[results[5]], built[results[6]], built[results[7]], built[results[8]], built[results[9]], built[results[10]],
				built[results[11]], built[results[12]], built[results[13]], built[results[14]]), built[results[15]]);
	}
}
