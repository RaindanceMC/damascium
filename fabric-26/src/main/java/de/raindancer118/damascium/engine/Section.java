package de.raindancer118.damascium.engine;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the render thread knows about a section. Most are empty and need none of it, so they have no object. */
final class Section {
	final int slot;
	final int x;
	final int y;
	final int z;
	final AABB box;
	/** Whether another section has its slot by now. Late results are for nobody then. */
	boolean isGone;
	/** See {@link SectionIds}, or -1. */
	int id = -1;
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
	boolean grass;
	int[] sortable;
	int[] sortableMarks;
	boolean sorting;
	/** Where the camera was that they are in order for. */
	Vec3 sortedFor = Vec3.ZERO;
	BlockEntity[] blockEntities = Mesh.NO_BLOCK_ENTITIES;
	/** When it was first shown, in milliseconds. 0 if it was not. */
	int since;
	/** When its blocks were read last, in nanoseconds. 0 if they were not. */
	long read;

	Section(int slot, int x, int y, int z) {
		this.slot = slot;
		this.x = x;
		this.y = y;
		this.z = z;
		box = box(x, y, z);
	}

	/** @return a new box around the blocks of a section */
	static AABB box(int x, int y, int z) {
		return new AABB(x << 4, y << 4, z << 4, (x << 4) + 16, (y << 4) + 16, (z << 4) + 16);
	}

	void take(Mesh mesh) {
		total = mesh.total;
		opaque = mesh.opaque();
		leaves = mesh.leaves;
		grass = mesh.grass;
		sortable = mesh.sortable;
		sortableMarks = mesh.sortableMarks;
		blockEntities = mesh.blockEntities;
	}

	boolean isEmpty() {
		return total == 0 && blockEntities.length == 0;
	}
}
