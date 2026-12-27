package de.raindancer118.damascium.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.lighting.LightEngine;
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
		int kinds = state.getLightDampening() == 0 ? 0 : BlockKinds.DIMS_LIGHT;
		for (var side : DIRECTIONS) {
			if (LightEngine.getOcclusionShape(state, side).isEmpty()) {
				kinds |= BlockKinds.OPEN << side.ordinal();
			}
		}
		return kinds;
	}

	/** @return whether the sections of a chunk say which blocks it has */
	static boolean knowsSections(BlockGetter chunk) {
		return chunk.getClass() == LevelChunk.class || chunk.getClass() == ProtoChunk.class;
	}

	/** @return whether the entity may pass through full cubes. Minecarts do so next to their rails */
	static boolean mayPassThroughCubes(Entity entity) {
		return entity instanceof AbstractMinecart;
	}

	static VoxelShape collisionShape(BlockState state, CollisionGetter level, BlockPos pos, CollisionContext context) {
		return context.getCollisionShape(state, level, pos);
	}
}
