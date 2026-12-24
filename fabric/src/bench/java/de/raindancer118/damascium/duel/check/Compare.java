package de.raindancer118.damascium.duel.check;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.CubicSampler;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The long ways that the mixins of {@link Checks} compare the shortcuts with. */
public final class Compare {
	private Compare() {}

	public static void around(CollisionGetter getter, Entity entity, AABB box, List<VoxelShape> others, List<VoxelShape> found) {
		var expected = new ArrayList<List<AABB>>();
		others.forEach(shape -> expected.add(shape.toAabbs()));
		if (entity != null && getter.getWorldBorder().isInsideCloseToBorder(entity, box)) {
			expected.add(getter.getWorldBorder().getCollisionShape().toAabbs());
		}
		Checks.blocks(getter, entity, box).forEach(hit -> expected.add(hit.shape().toAabbs()));
		var got = found.stream().map(VoxelShape::toAabbs).toList();
		Checks.same("colliders", expected.equals(got), () -> entity + " in " + box + " should hit " + expected + " but hits " + got);
		if (entity != null && getter instanceof Level level) {
			int solid = level.getEntities(entity, box.inflate(1.0E-7), EntitySelector.NO_SPECTATORS.and(entity::canCollideWith)).size();
			Checks.same("solid entities", level.getEntityCollisions(entity, box).size() == solid,
					() -> entity + " in " + box + " should touch " + solid);
		}
	}

	public static void supporting(CollisionGetter level, Entity entity, AABB box, Optional<BlockPos> found) {
		BlockPos best = null;
		double nearest = Double.MAX_VALUE;
		for (var hit : Checks.blocks(level, entity, box)) {
			double distance = hit.pos().distToCenterSqr(entity.position());
			if (distance < nearest || distance == nearest && (best == null || best.compareTo(hit.pos()) < 0)) {
				best = hit.pos();
				nearest = distance;
			}
		}
		var expected = Optional.ofNullable(best);
		Checks.same("supporting block", expected.equals(found), () -> entity + " stands on " + expected + " and not on " + found);
	}

	public static void wall(Direction direction, BlockGetter level, BlockPos from, BlockState here, BlockPos to, BlockState there,
			boolean wall) {
		boolean expected = Shapes.mergedFaceOccludes(here.getCollisionShape(level, from), there.getCollisionShape(level, to), direction);
		Checks.same("walls between fluids", expected == wall, () -> "from " + here + " at " + from + " " + direction + " to " + there);
	}

	public static void amount(BlockPos pos, Direction direction, FluidState expected, FluidState found) {
		Checks.same("fluids that spread", expected == found,
				() -> "from " + pos + " " + direction + " goes " + expected + " and not " + found);
	}

	public static void dry(Level level, AABB bounds, boolean dry) {
		if (dry) {
			boolean wet = BlockPos.betweenClosedStream(bounds.deflate(0.001))
					.anyMatch(pos -> level.isLoaded(pos) && !level.getFluidState(pos).isEmpty());
			Checks.same("no fluids", !wet, () -> "there is one in " + bounds);
		}
	}

	public static void haze(Vec3 at, CubicSampler.Vec3Fetcher color, Vec3 found) {
		var expected = CubicSampler.gaussianSampleVec3(at, color);
		Checks.same("sky and fog color", expected.equals(found), () -> "at " + at + " it is " + expected + " and not " + found);
	}

	public static void rain(Level level, BlockPos pos, Holder<Biome> found) {
		var expected = level.getBiome(pos);
		Checks.same("biome in the rain", expected == found, () -> "at " + pos + " it is " + expected + " and not " + found);
	}

	public static void draws(ChunkAccess chunk, long before, boolean skipped, long after) {
		var random = new LegacyRandomSource(0);
		random.seed.set(before);
		int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
		int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
		int y = Mth.randomBetweenInclusive(random, chunk.getMinBuildHeight(), chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1);
		var pos = new BlockPos(x, y, z);
		boolean quiet = y <= chunk.getMinBuildHeight() || chunk.getBlockState(pos).isRedstoneConductor(chunk, pos);
		Checks.same(quiet ? "places without mobs" : "places for mobs", quiet == skipped && after == (quiet ? random.seed.get() : before),
				() -> pos + " in " + chunk.getPos() + ", passed " + skipped);
	}

	/** @param found null if nobody knows without computing it */
	public static void biome(ServerChunkCache chunks, BlockPos pos, Holder<Biome> found) {
		if (found == null) {
			Checks.same("biomes near a border", true, null);
			return;
		}
		var level = (ServerLevel) chunks.getLevel();
		// A source that Damascium does not know, so this is Minecraft's own way
		var expected = new BiomeManager(level::getNoiseBiome, level.getBiomeManager().biomeZoomSeed).getBiome(pos);
		Checks.same("biomes", expected == found, () -> pos + " is in " + expected + " and not in " + found);
	}

	public static void tag(Collection<?> tags, TagKey<?> tag, boolean found) {
		Checks.same("tags", tags.contains(tag) == found, () -> tag + " " + found);
	}

	public static void chunk(Object expected, Object found) {
		Checks.same("recent chunk", expected == found, () -> found + " instead of " + expected);
	}
}
