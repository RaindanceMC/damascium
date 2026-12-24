package de.raindancer118.damascium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Everything that {@link BlockKinds}, {@link CollisionSweep} and {@link BlockColliders} have to ask in another way in other versions of
 * Minecraft. In one place, so that these three stay the same in every version.
 */
final class VersionedQuestions {
	private static final Direction[] DIRECTIONS = Direction.values();

	private VersionedQuestions() {}

	/** @return those bits of {@link BlockKinds} that are about light */
	static int lightKinds(BlockState state) {
		if (state.getBlock().hasDynamicShape() || state.cache == null) {
			return BlockKinds.DEPENDS_ON_PLACE;
		}
		int kinds = state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == 0 ? 0 : BlockKinds.DIMS_LIGHT;
		boolean isShaped = state.canOcclude() && state.useShapeForLightOcclusion();
		for (var side : DIRECTIONS) {
			if (!isShaped || state.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side).isEmpty()) {
				kinds |= BlockKinds.OPEN << side.ordinal();
			}
		}
		return kinds;
	}

	/** @return whether the sections of a chunk say which blocks it has. The debug world makes them up when somebody asks */
	static boolean knowsSections(BlockGetter chunk) {
		return chunk.getClass() == LevelChunk.class && !((LevelChunk) chunk).getLevel().isDebug() || chunk.getClass() == ProtoChunk.class;
	}

	/** @return whether the entity may pass through full cubes. Nobody can in this version */
	static boolean mayPassThroughCubes(Entity entity) {
		return false;
	}

	static VoxelShape collisionShape(BlockState state, CollisionGetter level, BlockPos pos, CollisionContext context) {
		return state.getCollisionShape(level, pos, context);
	}
}
