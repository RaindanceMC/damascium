package de.raindancer118.damascium.engine;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the render thread knows about the section in one slot. */
final class Section {
	final int slot;
	int x;
	int y;
	int z;
	AABB box;
	/** Changes when the slot gets another position, so late results for the old one are recognized. */
	int generation;
	/** Changes when nobody wants what the workers are building for it any more. */
	int build;
	boolean building;
	/** Built while nobody looks there, see {@link Workers#submitSpare}. */
	boolean spare;
	int base;
	int total;
	int opaque;
	/** Quads per opaque layer. */
	final int[] layers = new int[Layer.OPAQUE];
	/** Looks different with filled leaves. */
	boolean leaves;
	int[] sortable;
	int[] sortableMarks;
	boolean sorting;
	/** Where the camera was that they are in order for. */
	Vec3 sortedFor = Vec3.ZERO;
	BlockEntity[] blockEntities = Mesh.NO_BLOCK_ENTITIES;
	BlockEntity[] globalBlockEntities = Mesh.NO_BLOCK_ENTITIES;

	Section(int slot) {
		this.slot = slot;
	}

	void move(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
		box = new AABB(x << 4, y << 4, z << 4, (x << 4) + 16, (y << 4) + 16, (z << 4) + 16);
		generation++;
		sorting = false;
	}

	void take(Mesh mesh) {
		total = mesh.total;
		opaque = mesh.opaque();
		leaves = mesh.leaves;
		sortable = mesh.sortable;
		sortableMarks = mesh.sortableMarks;
		blockEntities = mesh.blockEntities;
		globalBlockEntities = mesh.globalBlockEntities;
	}

	boolean isEmpty() {
		return total == 0 && blockEntities.length + globalBlockEntities.length == 0;
	}
}
