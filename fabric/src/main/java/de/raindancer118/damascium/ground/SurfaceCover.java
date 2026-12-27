package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

/**
 * Puts grass, sand and deepslate on the stone of a new chunk, in place of {@code SurfaceSystem.buildSurface}. Below the surface most
 * answers only depend on the height, so {@link BelowSurface} asks once per height and whole layers are replaced at once. It writes into the
 * column at {@link #x} and {@link #z}. Theorem 7 of docs/proof/ground.md.
 */
public final class SurfaceCover implements BlockColumn {
	static final boolean IS_UNCHANGED = !ForeignMixins.isChanged(SurfaceSystem.class, "damascium$cover")
			&& Stream.concat(Arrays.stream(SurfaceRules.class.getDeclaredClasses()),
					Stream.of(SurfaceSystem.class, SurfaceRules.class, ProtoChunk.class)).noneMatch(ForeignMixins::isIn);
	/** Whether a region gets its biomes from the chunks and does nothing else. */
	private static final boolean ARE_LOOKUPS_UNCHANGED = Stream.of(WorldGenRegion.class, LevelReader.class)
			.noneMatch(ForeignMixins::isIn);
	private static final boolean IS_ZOOM_UNCHANGED = !ForeignMixins.isIn(BiomeManager.class);
	/** Instead of the height of the water above a block, if there is none. The rules know this value. */
	private static final int NO_WATER = Integer.MIN_VALUE;
	private static final int COLUMNS = 16 * 16;

	private final SurfaceSystem system;
	private final ChunkAccess chunk;
	private final BlockState stone;
	private final int bottom;
	private final int top;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int x;
	private int z;

	/** @param stone the only block that the rules replace */
	public static boolean isPossible(ChunkAccess chunk, BlockState stone) {
		return IS_UNCHANGED && chunk.getClass() == ProtoChunk.class && !chunk.isUpgrading() && BelowSurface.isSolid(stone);
	}

	public SurfaceCover(SurfaceSystem system, ChunkAccess chunk) {
		this.system = system;
		this.chunk = chunk;
		stone = system.defaultBlock;
		bottom = chunk.getMinBuildHeight();
		top = chunk.getMaxBuildHeight();
	}

	/** @param isFlat whether the biome at height 0 decides about pillars and icebergs, and not the one at the surface */
	public void build(RandomState random, BiomeManager level, Registry<Biome> registry, boolean isFlat, WorldGenerationContext world,
			NoiseChunk noise, SurfaceRules.RuleSource rules) {
		var biomes = nearbyBiomes(level);
		var below = new BelowSurface(rules, world, stone, bottom, top, any -> false);
		var context = new SurfaceRules.Context(system, random, chunk, noise, biomes::getBiome, registry, world);
		var rule = rules.apply(context);
		var ends = new int[COLUMNS];
		var scratch = new BlockPos.MutableBlockPos();
		for (int column = 0; column < COLUMNS; column++) {
			moveTo(column);
			int surface = surfaceHeight();
			var biome = biomes.getBiome(scratch.set(x, isFlat ? 0 : surface, z));
			if (biome.is(Biomes.ERODED_BADLANDS)) {
				system.erodedBadlandsExtension(this, x, z, surface, chunk);
			}
			context.updateXZ(x, z);
			int end = Math.max(bottom, below.endsAtSurface ? Math.min(context.getMinSurfaceLevel(), below.end) : below.end);
			ends[column] = end;
			// Asks again, because a pillar may have been put on top
			applyRules(context, rule, Math.min(surfaceHeight(), top - 1), end);
			applyVaryingRules(context, rule, below, end);
			if (biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN)) {
				system.frozenOceanExtension(context.getMinSurfaceLevel(), biome.value(), this, scratch, x, z, surface);
			}
		}
		fillBelow(below, ends);
	}

	private void moveTo(int column) {
		x = chunk.getPos().getMinBlockX() + (column >> 4);
		z = chunk.getPos().getMinBlockZ() + (column & 15);
	}

	/** The level looks for the chunk again for every biome, but only this one and those next to it are ever needed. */
	private BiomeManager nearbyBiomes(BiomeManager level) {
		if (!ARE_LOOKUPS_UNCHANGED) {
			return level;
		}
		if (level.noiseBiomeSource.getClass() != WorldGenRegion.class) {
			return cached(level.noiseBiomeSource, level);
		}
		var region = (WorldGenRegion) level.noiseBiomeSource;
		int minX = chunk.getPos().x - 1;
		int minZ = chunk.getPos().z - 1;
		var around = new ChunkAccess[9];
		for (int i = 0; i < 9; i++) {
			around[i] = region.getChunk(minX + i / 3, minZ + i % 3, ChunkStatus.BIOMES);
		}
		return cached((x, y, z) -> around[(QuartPos.toSection(x) - minX) * 3 + QuartPos.toSection(z) - minZ].getNoiseBiome(x, y, z), level);
	}

	private BiomeManager cached(BiomeManager.NoiseBiomeSource source, BiomeManager level) {
		return IS_ZOOM_UNCHANGED ? new ChunkBiomes(source, level.biomeZoomSeed, chunk.getPos(), chunk) : level.withDifferentSource(source);
	}

	/** @return the first free height */
	private int surfaceHeight() {
		return chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1;
	}

	/**
	 * Goes down the column as Minecraft does.
	 *
	 * @param end the lowest height for which it matters how much stone or water is above
	 */
	private void applyRules(SurfaceRules.Context context, SurfaceRules.SurfaceRule rule, int start, int end) {
		int stoneAbove = 0;
		int waterHeight = NO_WATER;
		int floor = Integer.MAX_VALUE;
		for (int y = start; y >= end; y--) {
			var state = getBlock(y);
			if (state.isAir()) {
				stoneAbove = 0;
				waterHeight = NO_WATER;
			} else if (!state.getFluidState().isEmpty()) {
				if (waterHeight == NO_WATER) {
					waterHeight = y + 1;
				}
			} else {
				stoneAbove++;
				if (floor >= y) {
					floor = findFloor(y);
				}
				if (state == stone) {
					context.updateY(stoneAbove, y - floor + 1, waterHeight, x, y, z);
					apply(rule, y);
				}
			}
		}
	}

	/** @return the lowest height that is connected with this one by solid blocks */
	private int findFloor(int y) {
		int floor = y;
		while (floor > bottom && isSolid(getBlock(floor - 1))) {
			floor--;
		}
		return floor;
	}

	private static boolean isSolid(BlockState state) {
		return !state.isAir() && state.getFluidState().isEmpty();
	}

	/** For the heights below, where the answer still depends on the place. */
	private void applyVaryingRules(SurfaceRules.Context context, SurfaceRules.SurfaceRule rule, BelowSurface below, int end) {
		for (int y = end - 1; y >= bottom; y--) {
			if (below.varies(y) && getBlock(y) == stone) {
				context.updateY(0, 0, NO_WATER, x, y, z);
				apply(rule, y);
			}
		}
	}

	private void apply(SurfaceRules.SurfaceRule rule, int y) {
		var state = rule.tryApply(x, y, z);
		if (state != null) {
			setBlock(y, state);
		}
	}

	/**
	 * Replaces the stone wherever the answer only depends on the height.
	 *
	 * @param ends the height for each column below which this is so
	 */
	private void fillBelow(BelowSurface below, int[] ends) {
		int lowest = Arrays.stream(ends).min().getAsInt();
		int highest = Arrays.stream(ends).max().getAsInt();
		int start = bottom;
		while (start < lowest) {
			var state = below.replacement(start);
			int end = start + 1;
			while (end < lowest && (end & 15) != 0 && below.replacement(end) == state) {
				end++;
			}
			if (state != null) {
				BlockRows.replace(chunk.getSection(chunk.getSectionIndex(start)), start & 15, (end - 1 & 15) + 1, stone, state);
			}
			start = end;
		}
		for (int y = lowest; y < highest; y++) {
			var state = below.replacement(y);
			for (int column = 0; state != null && column < COLUMNS; column++) {
				moveTo(column);
				if (y < ends[column] && getBlock(y) == stone) {
					setBlock(y, state);
				}
			}
		}
	}

	@Override
	public BlockState getBlock(int y) {
		if (y < bottom || y >= top) {
			return Blocks.VOID_AIR.defaultBlockState();
		}
		var section = chunk.getSection(chunk.getSectionIndex(y));
		return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : section.getBlockState(x & 15, y & 15, z & 15);
	}

	@Override
	public void setBlock(int y, BlockState state) {
		if (y >= bottom && y < top) {
			chunk.setBlockState(pos.set(x, y, z), state, false);
			if (!state.getFluidState().isEmpty()) {
				chunk.markPosForPostprocessing(pos);
			}
		}
	}
}
