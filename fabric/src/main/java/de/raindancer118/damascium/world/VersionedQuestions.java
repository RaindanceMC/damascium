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

/** What {@link BlockKinds}, {@link CollisionSweep} and {@link BlockColliders} have to ask differently in other versions of Minecraft. */
final class VersionedQuestions {
	private static final Direction[] DIRECTIONS = Direction.values();

	private VersionedQuestions() {
	}

	/** @return those {@link BlockKinds} that are about light */
	static int light(BlockState state) {
		if (state.getBlock().hasDynamicShape() || state.cache == null) {
			return BlockKinds.PLACED;
		}
		int kinds = state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == 0 ? 0 : BlockKinds.DIMS;
		boolean shaped = state.canOcclude() && state.useShapeForLightOcclusion();
		for (var side : DIRECTIONS) {
			if (!shaped || state.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side).isEmpty()) {
				kinds |= BlockKinds.OPEN << side.ordinal();
			}
		}
		return kinds;
	}

	/** @return whether the sections of a chunk say which blocks it has. The debug world makes them up when somebody asks */
	static boolean knowsSections(BlockGetter chunk) {
		return chunk.getClass() == LevelChunk.class && !((LevelChunk) chunk).getLevel().isDebug() || chunk.getClass() == ProtoChunk.class;
	}

	/** @return whether the entity may go through a full block */
	static boolean mayPass(Entity entity) {
		return false;
	}

	static VoxelShape shape(BlockState state, CollisionGetter level, BlockPos pos, CollisionContext who) {
		return state.getCollisionShape(level, pos, who);
	}
}
