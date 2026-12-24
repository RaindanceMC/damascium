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

/** Puts grass, sand and deepslate on the stone of a new chunk. See docs/proof/ground.md, theorem 7. */
public final class SurfaceCover implements BlockColumn {
	static final boolean MINECRAFTS = !ForeignMixins.isChanged(SurfaceSystem.class, "damascium$cover")
			&& Stream.concat(Arrays.stream(SurfaceRules.class.getDeclaredClasses()),
					Stream.of(SurfaceSystem.class, SurfaceRules.class, ProtoChunk.class)).noneMatch(ForeignMixins::isIn);
	private static final boolean ASKS_CHUNKS = Stream.of(WorldGenRegion.class, LevelReader.class).noneMatch(ForeignMixins::isIn);
	private static final boolean ZOOMS = !ForeignMixins.isIn(BiomeManager.class);
	private static final int DRY = Integer.MIN_VALUE;

	private final SurfaceSystem system;
	private final ChunkAccess chunk;
	private final BlockState stone;
	private final int bottom;
	private final int top;
	private final BlockPos.MutableBlockPos place = new BlockPos.MutableBlockPos();
	private int x;
	private int z;

	/** @param stone what all rules are about */
	public static boolean isPossible(ChunkAccess chunk, BlockState stone) {
		return MINECRAFTS && chunk.getClass() == ProtoChunk.class && !chunk.isUpgrading() && BelowSurface.isSolid(stone);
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
		var biomes = nearby(level);
		var beneath = new BelowSurface(rules, world, stone, bottom, top);
		var context = new SurfaceRules.Context(system, random, chunk, noise, biomes::getBiome, registry, world);
		var rule = rules.apply(context);
		var ends = new int[256];
		var other = new BlockPos.MutableBlockPos();
		for (int column = 0; column < 256; column++) {
			x = chunk.getPos().getMinBlockX() + (column >> 4);
			z = chunk.getPos().getMinBlockZ() + (column & 15);
			int surface = surface();
			var biome = biomes.getBiome(other.set(x, isFlat ? 0 : surface, z));
			if (biome.is(Biomes.ERODED_BADLANDS)) {
				system.erodedBadlandsExtension(this, x, z, surface, chunk);
			}
			context.updateXZ(x, z);
			int end = Math.max(bottom, beneath.hasSurface ? Math.min(context.getMinSurfaceLevel(), beneath.end) : beneath.end);
			ends[column] = end;
			cover(context, rule, Math.min(surface(), top - 1), end);
			for (int y = end - 1; y >= bottom; y--) {
				if (beneath.varies(y) && getBlock(y) == stone) {
					context.updateY(0, 0, DRY, x, y, z);
					apply(rule, y);
				}
			}
			if (biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN)) {
				system.frozenOceanExtension(context.getMinSurfaceLevel(), biome.value(), this, other, x, z, surface);
			}
		}
		fill(beneath, ends);
	}

	/** The level looks for the chunk again for every biome, but only those next to this one are ever needed. */
	private BiomeManager nearby(BiomeManager level) {
		if (!ASKS_CHUNKS) {
			return level;
		}
		if (level.noiseBiomeSource.getClass() != WorldGenRegion.class) {
			return zones(level.noiseBiomeSource, level);
		}
		var region = (WorldGenRegion) level.noiseBiomeSource;
		int minX = chunk.getPos().x - 1;
		int minZ = chunk.getPos().z - 1;
		var around = new ChunkAccess[9];
		for (int i = 0; i < 9; i++) {
			around[i] = region.getChunk(minX + i / 3, minZ + i % 3, ChunkStatus.BIOMES);
		}
		return zones((x, y, z) -> around[(QuartPos.toSection(x) - minX) * 3 + QuartPos.toSection(z) - minZ].getNoiseBiome(x, y, z), level);
	}

	private BiomeManager zones(BiomeManager.NoiseBiomeSource source, BiomeManager level) {
		return ZOOMS ? new ChunkBiomes(source, level.biomeZoomSeed, chunk.getPos(), chunk) : level.withDifferentSource(source);
	}

	private int surface() {
		return chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1;
	}

	/** Minecraft's way, from the top down to where it stops to matter. */
	private void cover(SurfaceRules.Context context, SurfaceRules.SurfaceRule rule, int from, int end) {
		int above = 0;
		int water = DRY;
		int floor = Integer.MAX_VALUE;
		for (int y = from; y >= end; y--) {
			var state = getBlock(y);
			if (state.isAir()) {
				above = 0;
				water = DRY;
			} else if (!state.getFluidState().isEmpty()) {
				if (water == DRY) {
					water = y + 1;
				}
			} else {
				above++;
				if (floor >= y) {
					floor = y;
					while (floor > bottom && isStone(getBlock(floor - 1))) {
						floor--;
					}
				}
				if (state == stone) {
					context.updateY(above, y - floor + 1, water, x, y, z);
					apply(rule, y);
				}
			}
		}
	}

	private static boolean isStone(BlockState state) {
		return !state.isAir() && state.getFluidState().isEmpty();
	}

	private void apply(SurfaceRules.SurfaceRule rule, int y) {
		var state = rule.tryApply(x, y, z);
		if (state != null) {
			setBlock(y, state);
		}
	}

	/** @param ends for each column where the answers from beneath end */
	private void fill(BelowSurface beneath, int[] ends) {
		int lowest = Arrays.stream(ends).min().getAsInt();
		int highest = Arrays.stream(ends).max().getAsInt();
		int from = bottom;
		while (from < lowest) {
			var state = beneath.becomes(from);
			int to = from + 1;
			while (to < lowest && (to & 15) != 0 && beneath.becomes(to) == state) {
				to++;
			}
			if (state != null) {
				BlockRows.replace(chunk.getSection(chunk.getSectionIndex(from)), from & 15, (to - 1 & 15) + 1, stone, state);
			}
			from = to;
		}
		for (int y = lowest; y < highest; y++) {
			var state = beneath.becomes(y);
			for (int column = 0; state != null && column < 256; column++) {
				x = chunk.getPos().getMinBlockX() + (column >> 4);
				z = chunk.getPos().getMinBlockZ() + (column & 15);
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
			chunk.setBlockState(place.set(x, y, z), state, false);
			if (!state.getFluidState().isEmpty()) {
				chunk.markPosForPostprocessing(place);
			}
		}
	}
}
