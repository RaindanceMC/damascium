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

/**
 * Shares the water levels of caves between the chunks of a world. Up to nine chunks need the same one, and Minecraft searches the surface
 * in 13 columns for each of them again. Used by several threads at once, without locks: entries never change, and a lost one is only
 * computed again. Theorem 9 of docs/proof/ground.md.
 */
public final class AquiferLevels {
	/** Implemented by {@code RandomState}, which lives as long as the world. */
	public interface Owner {
		AquiferLevels damascium$aquiferLevels();

		void damascium$setAquiferLevels(AquiferLevels levels);
	}

	/** Implemented by {@code NoiseBasedAquifer}. */
	public interface User {
		/** @param levels null if the aquifer has to compute all levels itself */
		void damascium$setAquiferLevels(AquiferLevels levels);
	}

	/** @param isStored whether the chunk that asked had stored the column, see {@link #isStored} */
	private record Entry(long position, boolean isStored, Aquifer.FluidStatus fluid) {}

	private static final int SIZE = 1 << 14;

	/** What the value of a function depends on, from worst to best. */
	private static final int UNKNOWN = 0;
	/** Only on the position. */
	private static final int KNOWN = 1;
	/** Only on the column. */
	private static final int LEVEL = 2;

	private static final boolean IS_UNCHANGED = NoiseFill.IS_UNCHANGED
			&& Stream.of(RandomState.class, NoiseRouter.class, NoiseSettings.class, NoiseChunk.FlatCache.class, OverworldBiomeBuilder.class,
					CubicSpline.Multipoint.class, CubicSpline.Constant.class).noneMatch(ForeignMixins::isIn);

	/** Null if the theorem does not hold for this world. */
	private final Entry[] entries;
	private final NoiseGeneratorSettings settings;
	private final NoiseSettings heights;
	private final Aquifer.FluidPicker fluids;

	private AquiferLevels(boolean isPossible, NoiseGeneratorSettings settings, NoiseSettings heights, Aquifer.FluidPicker fluids) {
		entries = isPossible ? new Entry[SIZE] : null;
		this.settings = settings;
		this.heights = heights;
		this.fluids = fluids;
	}

	/** @return the levels of this world, or null if every chunk has to compute its own */
	public static AquiferLevels of(RandomState world, NoiseGeneratorSettings settings, NoiseSettings heights, Aquifer.FluidPicker fluids,
			Blender blender) {
		if (blender != Blender.empty()) {
			return null;
		}
		var owner = (Owner) (Object) world;
		var levels = owner.damascium$aquiferLevels();
		if (levels == null) {
			boolean isPossible = IS_UNCHANGED && fluids.getClass().getNestHost() == NoiseBasedChunkGenerator.class
					&& isKnown(world.router());
			levels = new AquiferLevels(isPossible, settings, heights, fluids);
			owner.damascium$setAquiferLevels(levels);
		}
		boolean fits = levels.settings == settings && levels.fluids == fluids && levels.heights.equals(heights);
		return levels.entries != null && fits ? levels : null;
	}

	/** @return whether everything that decides about a water level only depends on the position */
	static boolean isKnown(NoiseRouter router) {
		var classified = new IdentityHashMap<DensityFunction, Integer>();
		return Stream
				.of(router.initialDensityWithoutJaggedness(), router.erosion(), router.depth(), router.fluidLevelFloodednessNoise(),
						router.fluidLevelSpreadNoise(), router.lavaNoise())
				.allMatch(function -> classify(function, classified) != UNKNOWN);
	}

	private static int classify(DensityFunction function, IdentityHashMap<DensityFunction, Integer> classified) {
		var before = classified.get(function);
		if (before != null) {
			return before;
		}
		int result = ForeignMixins.isIn(function.getClass()) ? UNKNOWN : switch (function) {
			case DensityFunctions.HolderHolder holder -> classify(holder.function().value(), classified);
			case DensityFunctions.Marker marker -> {
				int inside = classify(marker.wrapped(), classified);
				boolean isColumnCache = marker.type() == DensityFunctions.Marker.Type.FlatCache
						|| marker.type() == DensityFunctions.Marker.Type.Cache2D;
				yield isColumnCache && inside != LEVEL ? UNKNOWN : inside;
			}
			case DensityFunctions.Constant constant -> LEVEL;
			case DensityFunctions.ShiftA shift -> LEVEL;
			case DensityFunctions.ShiftB shift -> LEVEL;
			case DensityFunctions.EndIslandDensityFunction islands -> LEVEL;
			case DensityFunctions.BlendAlpha alpha -> LEVEL;
			case DensityFunctions.BlendOffset offset -> LEVEL;
			case DensityFunctions.ShiftedNoise noise ->
				Math.min(isFlat(noise) ? LEVEL : KNOWN, classifyAll(classified, noise.shiftX(), noise.shiftY(), noise.shiftZ()));
			case DensityFunctions.Noise noise -> KNOWN;
			case DensityFunctions.Shift shift -> KNOWN;
			case DensityFunctions.YClampedGradient gradient -> KNOWN;
			case BlendedNoise noise when noise.getClass() == BlendedNoise.class -> KNOWN;
			case DensityFunctions.WeirdScaledSampler noise -> Math.min(KNOWN, classify(noise.input(), classified));
			case DensityFunctions.BlendDensity blend -> classify(blend.input(), classified);
			case DensityFunctions.Ap2 pair -> classifyAll(classified, pair.argument1(), pair.argument2());
			case DensityFunctions.MulOrAdd single -> classify(single.input(), classified);
			case DensityFunctions.Mapped single -> classify(single.input(), classified);
			case DensityFunctions.Clamp single -> classify(single.input(), classified);
			case DensityFunctions.RangeChoice choice ->
				classifyAll(classified, choice.input(), choice.whenInRange(), choice.whenOutOfRange());
			case DensityFunctions.Spline spline -> classify(spline.spline(), classified);
			default -> UNKNOWN;
		};
		classified.put(function, result);
		return result;
	}

	private static int classifyAll(IdentityHashMap<DensityFunction, Integer> classified, DensityFunction... functions) {
		int worst = LEVEL;
		for (var function : functions) {
			worst = Math.min(worst, classify(function, classified));
		}
		return worst;
	}

	private static int classify(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> spline,
			IdentityHashMap<DensityFunction, Integer> classified) {
		if (!(spline instanceof CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> points)) {
			return spline instanceof CubicSpline.Constant ? LEVEL : UNKNOWN;
		}
		int worst = classify(points.coordinate().function().value(), classified);
		for (var value : points.values()) {
			worst = Math.min(worst, classify(value, classified));
		}
		return worst;
	}

	/** The height is multiplied by 0. ±0 plus anything but −0 is the same number for both signs. */
	private static boolean isFlat(DensityFunctions.ShiftedNoise noise) {
		return noise.yScale() == 0 && unwrap(noise.shiftY()) instanceof DensityFunctions.Constant constant
				&& Double.doubleToRawLongBits(constant.value()) != Double.doubleToRawLongBits(-0.0);
	}

	private static DensityFunction unwrap(DensityFunction function) {
		return function instanceof DensityFunctions.HolderHolder holder ? unwrap(holder.function().value()) : function;
	}

	/** @return whether the {@link NoiseChunk.FlatCache} of this chunk has the column, so that it answers for the corner of 4 x 4 blocks */
	public static boolean isStored(NoiseChunk noise, int x, int z) {
		int column = QuartPos.fromBlock(x) - noise.firstNoiseX;
		int row = QuartPos.fromBlock(z) - noise.firstNoiseZ;
		return column >= 0 && row >= 0 && column <= noise.noiseSizeXZ && row <= noise.noiseSizeXZ;
	}

	/** @return null if no chunk has computed this level yet */
	public Aquifer.FluidStatus get(int x, int y, int z, boolean isStored) {
		long position = BlockPos.asLong(x, y, z);
		var entry = entries[index(position)];
		return entry != null && entry.position == position && entry.isStored == isStored ? entry.fluid : null;
	}

	public void put(int x, int y, int z, boolean isStored, Aquifer.FluidStatus fluid) {
		long position = BlockPos.asLong(x, y, z);
		entries[index(position)] = new Entry(position, isStored, fluid);
	}

	/** Cells close to each other never share an index: there are 16 of them along x and z, and 64 upwards. */
	private static int index(long position) {
		return BlockPos.getX(position) >> 4 & 15 | (BlockPos.getZ(position) >> 4 & 15) << 4
				| (Math.floorDiv(BlockPos.getY(position), 12) & 63) << 8;
	}
}
