package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.lwjgl.system.MemoryUtil;

/** The finished geometry of one section, on its way from a worker to the graphics card. */
final class Mesh {
	/** Three opaque layers with all sides each, then translucent and tripwire. */
	static final int GROUPS = Layer.OPAQUE * Quads.SIDES + 2;
	static final int TRANSLUCENT = Layer.OPAQUE * Quads.SIDES;
	static final int TRIPWIRE = TRANSLUCENT + 1;
	static final BlockEntity[] NO_BLOCK_ENTITIES = {};

	/** Null if there is nothing to draw. */
	ByteBuffer quads;
	/** Two numbers per opaque quad, see {@link Quads#low} and {@link Quads#high}. */
	ByteBuffer boxes;
	/** One {@link Mark} per quad, null unless a shader pack wants them. */
	ByteBuffer marks;
	final int[] counts = new int[GROUPS];
	int total;
	/** Bounds in 1/4 block, 8 bits per axis, shifted by 8 blocks. */
	int low;
	int high;
	/** One bit per side of the solid layer that has faces of something else than closed blocks. See docs/PROOF.md, lemma 7. */
	int leaks;
	long sight = Grid.OPEN;
	boolean leaves;
	/** Some quad outside of the translucent layer has a corner with less than full alpha. */
	boolean sheer;
	BlockEntity[] blockEntities = NO_BLOCK_ENTITIES;
	BlockEntity[] globalBlockEntities = NO_BLOCK_ENTITIES;
	/** How many of the translucent quads face up, those come first and all others face down. -1 if it is not like that. */
	int up = -1;
	/** The translucent quads, if their order depends on the camera. */
	int[] sortable;
	int[] sortableMarks;

	int opaque() {
		return total - counts[TRANSLUCENT] - counts[TRIPWIRE];
	}

	void free() {
		if (quads != null) {
			MemoryUtil.memFree(quads);
			quads = null;
			MemoryUtil.memFree(boxes);
			boxes = null;
			MemoryUtil.memFree(marks);
			marks = null;
		}
	}
}
