package de.raindancer118.damascium.memory;

import net.minecraft.world.phys.shapes.VoxelShape;

/** What a block keeps of the shape of a side. NeoForge has one of its own. */
final class FaceShapes {
	private FaceShapes() {}

	static VoxelShape kept(VoxelShape side) {
		return side;
	}
}
