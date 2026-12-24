package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.IdentityHashMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.util.CubicSpline;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

/** How high the water of the caves stands, for all chunks around that need the same. docs/proof/ground.md, theorem 9. */
public final class AquiferLevels {
	/** Something that keeps them as long as the world is there. */
	public interface Owner {
		AquiferLevels damascium$springs();

		void damascium$springs(AquiferLevels springs);
	}

	/** An aquifer that can look them up. */
	public interface User {
		void damascium$use(AquiferLevels springs);
	}

	/** @param isStored whether the chunk that asked had stored the column */
	private record Spring(long place, boolean isStored, Aquifer.FluidStatus fluid) {}

	private static final int SIZE = 1 << 14;
	private static final int UNKNOWN = 0;
	private static final int KNOWN = 1;
	private static final int LEVEL = 2;
	private static final boolean MINECRAFTS = NoiseFill.MINECRAFTS
			&& Stream.of(RandomState.class, NoiseRouter.class, NoiseSettings.class, NoiseChunk.FlatCache.class, OverworldBiomeBuilder.class,
					CubicSpline.Multipoint.class, CubicSpline.Constant.class).noneMatch(ForeignMixins::isIn);

	private final Spring[] springs;
	private final NoiseGeneratorSettings settings;
	private final NoiseSettings heights;
	private final Aquifer.FluidPicker fluids;

	private AquiferLevels(boolean isPossible, NoiseGeneratorSettings settings, NoiseSettings heights, Aquifer.FluidPicker fluids) {
		springs = isPossible ? new Spring[SIZE] : null;
		this.settings = settings;
		this.heights = heights;
		this.fluids = fluids;
	}

	/** @return those of this world, or null if every chunk has to find its own */
	public static AquiferLevels of(RandomState world, NoiseGeneratorSettings settings, NoiseSettings heights, Aquifer.FluidPicker fluids,
			Blender blender) {
		if (blender != Blender.empty()) {
			return null;
		}
		var owner = (Owner) (Object) world;
		var known = owner.damascium$springs();
		if (known == null) {
			known = new AquiferLevels(
					MINECRAFTS && fluids.getClass().getNestHost() == NoiseBasedChunkGenerator.class && isKnown(world.router()), settings,
					heights, fluids);
			owner.damascium$springs(known);
		}
		return known.springs != null && known.settings == settings && known.fluids == fluids && known.heights.equals(heights) ? known
				: null;
	}

	static boolean isKnown(NoiseRouter router) {
		var seen = new IdentityHashMap<DensityFunction, Integer>();
		return Stream
				.of(router.initialDensityWithoutJaggedness(), router.erosion(), router.depth(), router.fluidLevelFloodednessNoise(),
						router.fluidLevelSpreadNoise(), router.lavaNoise())
				.allMatch(function -> look(function, seen) != UNKNOWN);
	}

	private static int look(DensityFunction function, IdentityHashMap<DensityFunction, Integer> seen) {
		var before = seen.get(function);
		if (before != null) {
			return before;
		}
		int found = ForeignMixins.isIn(function.getClass()) ? UNKNOWN : switch (function) {
			case DensityFunctions.HolderHolder holder -> look(holder.function().value(), seen);
			case DensityFunctions.Marker marker -> {
				int inside = look(marker.wrapped(), seen);
				boolean isColumn = marker.type() == DensityFunctions.Marker.Type.FlatCache
						|| marker.type() == DensityFunctions.Marker.Type.Cache2D;
				yield isColumn && inside != LEVEL ? UNKNOWN : inside;
			}
			case DensityFunctions.Constant constant -> LEVEL;
			case DensityFunctions.ShiftA shift -> LEVEL;
			case DensityFunctions.ShiftB shift -> LEVEL;
			case DensityFunctions.EndIslandDensityFunction islands -> LEVEL;
			case DensityFunctions.BlendAlpha alpha -> LEVEL;
			case DensityFunctions.BlendOffset offset -> LEVEL;
			case DensityFunctions.ShiftedNoise noise ->
				Math.min(isFlat(noise) ? LEVEL : KNOWN, all(seen, noise.shiftX(), noise.shiftY(), noise.shiftZ()));
			case DensityFunctions.Noise noise -> KNOWN;
			case DensityFunctions.Shift shift -> KNOWN;
			case DensityFunctions.YClampedGradient gradient -> KNOWN;
			case BlendedNoise noise when noise.getClass() == BlendedNoise.class -> KNOWN;
			case DensityFunctions.WeirdScaledSampler noise -> Math.min(KNOWN, look(noise.input(), seen));
			case DensityFunctions.BlendDensity blend -> look(blend.input(), seen);
			case DensityFunctions.Ap2 pair -> all(seen, pair.argument1(), pair.argument2());
			case DensityFunctions.MulOrAdd one -> look(one.input(), seen);
			case DensityFunctions.Mapped one -> look(one.input(), seen);
			case DensityFunctions.Clamp one -> look(one.input(), seen);
			case DensityFunctions.RangeChoice choice -> all(seen, choice.input(), choice.whenInRange(), choice.whenOutOfRange());
			case DensityFunctions.Spline spline -> look(spline.spline(), seen);
			default -> UNKNOWN;
		};
		seen.put(function, found);
		return found;
	}

	private static int all(IdentityHashMap<DensityFunction, Integer> seen, DensityFunction... functions) {
		int worst = LEVEL;
		for (var function : functions) {
			worst = Math.min(worst, look(function, seen));
		}
		return worst;
	}

	private static int look(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> spline,
			IdentityHashMap<DensityFunction, Integer> seen) {
		if (!(spline instanceof CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> points)) {
			return spline instanceof CubicSpline.Constant ? LEVEL : UNKNOWN;
		}
		int worst = look(points.coordinate().function().value(), seen);
		for (var value : points.values()) {
			worst = Math.min(worst, look(value, seen));
		}
		return worst;
	}

	/** ±0 plus anything but −0 is the same number for both signs. */
	private static boolean isFlat(DensityFunctions.ShiftedNoise noise) {
		return noise.yScale() == 0 && named(noise.shiftY()) instanceof DensityFunctions.Constant constant
				&& Double.doubleToRawLongBits(constant.value()) != Double.doubleToRawLongBits(-0.0);
	}

	private static DensityFunction named(DensityFunction function) {
		return function instanceof DensityFunctions.HolderHolder holder ? named(holder.function().value()) : function;
	}

	/** Whether {@link NoiseChunk.FlatCache} answers for this column itself. */
	public static boolean isStored(NoiseChunk noise, int x, int z) {
		int column = QuartPos.fromBlock(x) - noise.firstNoiseX;
		int row = QuartPos.fromBlock(z) - noise.firstNoiseZ;
		return column >= 0 && row >= 0 && column <= noise.noiseSizeXZ && row <= noise.noiseSizeXZ;
	}

	/** @return null if nobody has worked it out yet */
	public Aquifer.FluidStatus find(int x, int y, int z, boolean isStored) {
		long place = BlockPos.asLong(x, y, z);
		var spring = springs[index(place)];
		return spring != null && spring.place == place && spring.isStored == isStored ? spring.fluid : null;
	}

	public void keep(int x, int y, int z, boolean isStored, Aquifer.FluidStatus fluid) {
		long place = BlockPos.asLong(x, y, z);
		springs[index(place)] = new Spring(place, isStored, fluid);
	}

	/** Cells that are next to each other never meet: 16 along x and z, and 64 of them upwards. */
	private static int index(long place) {
		return BlockPos.getX(place) >> 4 & 15 | (BlockPos.getZ(place) >> 4 & 15) << 4 | (Math.floorDiv(BlockPos.getY(place), 12) & 63) << 8;
	}
}
