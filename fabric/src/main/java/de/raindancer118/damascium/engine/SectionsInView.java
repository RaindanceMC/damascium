package de.raindancer118.damascium.engine;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Finds those sections of a list that are in view and writes the draws for them, from their boxes alone. The processor does all of it, so
 * hidden ones are drawn as well. See docs/PROOF.md, lemma 14. The arithmetic is the one of cull.csh.
 */
final class SectionsInView {
	static final int COMMAND_BYTES = 20;
	/** Sides facing the camera fall into at most this many separate runs. */
	private static final int RUNS = 4;
	/** How far behind a side something still counts as facing the eye, in blocks. */
	private static final float EDGE_ON = 0.001F;

	private final DrawTable table;
	private int[] ids = new int[256];
	/** One bit per side that faces the camera. */
	private byte[] sides = new byte[256];
	private int found;
	/** How many of them are in front of the fog, those come first. */
	private int fogFree;
	/** How many of the draws written last are theirs. */
	int fogFreeDraws;

	SectionsInView(DrawTable table) {
		this.table = table;
	}

	/**
	 * Finds the sections in view, in the given order but for those in front of the fog, which come first.
	 *
	 * @param candidates ids, of which the first {@code count} matter
	 * @param planes around the view, from the camera
	 * @param eye from the camera, see {@link CameraPrecision#eye}
	 * @param narrowed what may be seen in the same view, or null
	 * @param fogFreeDistance sections count as in front of the fog if no point of them is further away from the camera
	 */
	void find(int[] candidates, int count, Vector4f[] planes, Vec3 camera, Vector3f eye, ViewReach narrowed, float fogFreeDistance) {
		if (ids.length < count) {
			ids = new int[count + count / 2];
			sides = new byte[ids.length];
		}
		fogFree = 0;
		int others = ids.length;
		for (int i = 0; i < count; i++) {
			int id = candidates[i];
			if (narrowed != null && !narrowed.meets(table.slot(id)) && !table.leansOut(id)) {
				continue;
			}
			int low = table.low(id);
			int high = table.high(id);
			float x = (float) (table.x(id) - camera.x) - 8;
			float y = (float) (table.y(id) - camera.y) - 8;
			float z = (float) (table.z(id) - camera.z) - 8;
			float lowX = x + (low & 0xFF) / 4F;
			float lowY = y + (low >> 8 & 0xFF) / 4F;
			float lowZ = z + (low >> 16 & 0xFF) / 4F;
			float highX = x + (high & 0xFF) / 4F;
			float highY = y + (high >> 8 & 0xFF) / 4F;
			float highZ = z + (high >> 16 & 0xFF) / 4F;
			if (!ViewFrustum.touches(planes, planes.length, lowX, lowY, lowZ, highX, highY, highZ)) {
				continue;
			}
			float farthest = square(farther(lowX, highX)) + square(farther(lowY, highY)) + square(farther(lowZ, highZ));
			int at = farthest < fogFreeDistance * fogFreeDistance ? fogFree++ : --others;
			ids[at] = id;
			sides[at] = (byte) (1 << Quads.ANY | (highY > eye.y - EDGE_ON ? 1 << Quads.DOWN : 0)
					| (highX > eye.x - EDGE_ON ? 1 << Quads.WEST : 0) | (highZ > eye.z - EDGE_ON ? 1 << Quads.NORTH : 0)
					| (lowY < eye.y + EDGE_ON ? 1 << Quads.UP : 0) | (lowZ < eye.z + EDGE_ON ? 1 << Quads.SOUTH : 0)
					| (lowX < eye.x + EDGE_ON ? 1 << Quads.EAST : 0));
		}
		append(others);
	}

	/** Puts the ones in the fog behind the others. They were written from the end on, so they are in reverse order. */
	private void append(int others) {
		for (int first = others, last = ids.length - 1; first < last; first++, last--) {
			int id = ids[first];
			ids[first] = ids[last];
			ids[last] = id;
			byte side = sides[first];
			sides[first] = sides[last];
			sides[last] = side;
		}
		int count = ids.length - others;
		System.arraycopy(ids, others, ids, fogFree, count);
		System.arraycopy(sides, others, sides, fogFree, count);
		found = fogFree + count;
	}

	private static float farther(float low, float high) {
		return Math.max(-low, high);
	}

	private static float square(float value) {
		return value * value;
	}

	/** @return room for how many draws {@link #write} needs */
	int mostDraws(int layer) {
		return layer < Layer.OPAQUE ? RUNS * found : found;
	}

	/**
	 * Writes the draws of one layer for the sections found last.
	 *
	 * @param to where they go, {@link #COMMAND_BYTES} each
	 * @return how many there are
	 */
	int write(int layer, long to) {
		return write(layer, to, 0);
	}

	/**
	 * The same for {@code glMultiDrawElementsBaseVertex}, which wants the lengths of all draws in one array and the first vertices in
	 * another.
	 *
	 * @param firstVertices where those go, in bytes from where the lengths go. 0 for whole commands
	 */
	int write(int layer, long to, long firstVertices) {
		int size = firstVertices == 0 ? COMMAND_BYTES : 4;
		long at = to;
		for (int i = 0; i < found; i++) {
			if (i == fogFree) {
				fogFreeDraws = (int) ((at - to) / size);
			}
			int id = ids[i];
			int total = table.total(id, layer);
			if (total == 0) {
				continue;
			}
			int first = table.first(id, layer);
			at = layer < Layer.OPAQUE ? writeRuns(at, id, layer, sides[i], first, firstVertices) : put(at, first, total, id, firstVertices);
		}
		int draws = (int) ((at - to) / size);
		if (fogFree == found) {
			fogFreeDraws = draws;
		}
		return draws;
	}

	/** One draw for each run of sides next to each other that face the camera. */
	private long writeRuns(long at, int id, int layer, byte facing, int first, long firstVertices) {
		int run = 0;
		for (int side = 0; side < Quads.SIDES; side++) {
			int quads = table.count(id, layer, side);
			if (quads == 0) {
				continue;
			}
			if ((facing >> side & 1) != 0) {
				run += quads;
			} else if (run > 0) {
				at = put(at, first - run, run, id, firstVertices);
				run = 0;
			}
			first += quads;
		}
		return run > 0 ? put(at, first - run, run, id, firstVertices) : at;
	}

	private static long put(long at, int first, int quads, int id, long firstVertices) {
		MemoryUtil.memPutInt(at, 6 * quads);
		if (firstVertices != 0) {
			MemoryUtil.memPutInt(at + firstVertices, 4 * first);
			return at + 4;
		}
		MemoryUtil.memPutInt(at + 4, 1);
		MemoryUtil.memPutInt(at + 8, 0);
		MemoryUtil.memPutInt(at + 12, 4 * first);
		MemoryUtil.memPutInt(at + 16, id);
		return at + COMMAND_BYTES;
	}
}
