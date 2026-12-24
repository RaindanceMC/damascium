package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether the side of a block shows next to another block, by {@link Block#shouldRenderFace}. That compares two shapes, or finds them in a
 * hash map. For nearly all pairs a few bits per state give the same answer.
 */
final class FaceOcclusion {
	/** The lowest six bits: the block has nothing on this side that could be covered. */
	private static final int COVERS = 1 << 6;
	private static final int FULL = 1 << 7;
	/** The shape depends on the place. */
	private static final int DYNAMIC = 1 << 8;
	/** A full block that covers and can be covered on every side. */
	static final int WHOLE = COVERS | FULL;
	/** May hide sides of its neighbours for reasons of its own. */
	private static final int HIDES = 1 << 9;
	private static final Direction[] DIRECTIONS = Direction.values();

	private FaceOcclusion() {}

	static int of(BlockState state) {
		if (state.getBlock().hasDynamicShape()) {
			return DYNAMIC;
		}
		int cover = Additions.hidesNeighbours(state) ? HIDES : 0;
		for (int side = 0; side < 6; side++) {
			if (state.getFaceOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, DIRECTIONS[side]).isEmpty()) {
				cover |= 1 << side;
			}
		}
		if (state.canOcclude()) {
			cover |= COVERS;
			if (state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
				cover |= FULL;
			}
		}
		return cover;
	}

	/** @return true if the block hides everything behind it, wherever it stands */
	static boolean isFull(int cover) {
		return (cover & FULL) != 0;
	}

	/** @param next is moved to the neighbour if its shape has to be looked at */
	static boolean shows(BlockState state, int cover, BlockState neighbour, int neighbours, int side, BlockGetter level, BlockPos pos,
			BlockPos.MutableBlockPos next) {
		var direction = DIRECTIONS[side];
		if (((cover | neighbours) & DYNAMIC | neighbours & HIDES) == 0) {
			if (state.skipRendering(neighbour, direction)) {
				return false;
			}
			if ((neighbours & COVERS) == 0 || (cover >> side & 1) != 0) {
				return true;
			}
			if ((neighbours & FULL) != 0) {
				return false;
			}
		}
		return Block.shouldRenderFace(state, level, pos, direction, next.setWithOffset(pos, direction));
	}
}
