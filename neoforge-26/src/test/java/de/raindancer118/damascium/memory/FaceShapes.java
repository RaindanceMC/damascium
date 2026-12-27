package de.raindancer118.damascium.memory;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** NeoForge has the same shape for every side that is full, whatever the rest of the block looks like. */
final class FaceShapes {
	private FaceShapes() {}

	static VoxelShape kept(VoxelShape side) {
		return side != Shapes.empty() && Block.isShapeFullBlock(side) ? Shapes.block() : side;
	}
}
