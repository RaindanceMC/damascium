package de.raindancer118.damascium.engine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Whether the side of a block shows next to another block, by {@link Block#shouldRenderFace}. Two bits per side answer that for nearly all
 * pairs, the others have to compare two shapes.
 */
final class FaceOcclusion {
	/** The lowest six bits: there is nothing on this side. The next six: this side is a full square. */
	private static final int FULL = 6;
	/** A full block that covers and can be covered on every side. */
	static final int WHOLE = 0b111111 << FULL;

	private FaceOcclusion() {}

	static int of(BlockState state) {
		int cover = 0;
		for (int side = 0; side < 6; side++) {
			// Minecraft compares the objects, too
			var shape = state.getFaceOcclusionShape(PackedQuad.DIRECTIONS[side]);
			cover |= (shape == Shapes.empty() ? 1 : 0) << side | (shape == Shapes.block() ? 1 : 0) << side + FULL;
		}
		return cover;
	}

	static boolean shows(BlockState state, int cover, BlockState neighbour, int neighbours, int side) {
		int facing = side ^ 1;
		if ((neighbours >> facing + FULL & 1) != 0) {
			return false;
		}
		var direction = PackedQuad.DIRECTIONS[side];
		if (state.skipRendering(neighbour, direction)) {
			return false;
		}
		return (neighbours >> facing & 1 | cover >> side & 1) != 0 || Block.shouldRenderFace(state, neighbour, direction);
	}
}
