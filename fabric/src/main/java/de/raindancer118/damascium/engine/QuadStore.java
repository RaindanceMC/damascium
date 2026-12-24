package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/** The quads of a section while it is being built, one list for each layer and side. The lists keep their room for the next section. */
final class QuadStore {
	/** Whether to store both sides of a plane as one quad, see {@link QuadPairs}. */
	static boolean pairing = true;

	private static final int FIRST_ROOM = 256;

	private final int[][] quads = new int[Mesh.GROUPS][FIRST_ROOM * Quads.INTS];
	/** The smallest and the largest corner of each quad, see {@link Quads#low}. */
	private final int[][] boxes = new int[Mesh.GROUPS][2 * FIRST_ROOM];
	/** One {@link Mark} per quad, null unless a shader pack wants them. */
	private int[][] marks;
	private final int[] counts = new int[Mesh.GROUPS];
	private final QuadPacker packer = new QuadPacker();

	void start(boolean marked) {
		if (!marked) {
			marks = null;
		} else if (marks == null) {
			marks = new int[Mesh.GROUPS][FIRST_ROOM];
		}
	}

	/**
	 * Makes room for one more quad, which the caller writes to {@link #quads(int)} before it calls {@link #added}.
	 *
	 * @param low and high its box
	 * @return where it goes, or -1 if there are too many
	 */
	int add(int group, int low, int high, int mark) {
		int count = counts[group];
		if (count == QuadPacker.MOST) {
			return -1;
		}
		if (quads[group].length < (count + 1) * Quads.INTS) {
			quads[group] = Arrays.copyOf(quads[group], quads[group].length * 2);
			boxes[group] = Arrays.copyOf(boxes[group], boxes[group].length * 2);
		}
		if (marks != null) {
			if (marks[group].length == count) {
				marks[group] = Arrays.copyOf(marks[group], count * 2);
			}
			marks[group][count] = mark;
		}
		boxes[group][2 * count] = low;
		boxes[group][2 * count + 1] = high;
		counts[group]++;
		return count * Quads.INTS;
	}

	int[] quads(int group) {
		return quads[group];
	}

	/** The last quad of the group is complete. If it is the back of the one before, the two become one. */
	void added(int group) {
		if (group < Quads.SIDES || marks != null) {
			return;
		}
		int last = (counts[group] - 1) * Quads.INTS;
		QuadPairs.disguise(quads[group], last);
		int kind = QuadPairs.kind(group);
		if (kind != QuadPairs.NONE && last > 0 && pairing && QuadPairs.join(quads[group], last, kind)) {
			counts[group]--;
		}
	}

	/** Hands everything over, lined up for the graphics card, and starts from scratch. */
	void pack(Mesh mesh, float cameraX, float cameraY, float cameraZ) {
		System.arraycopy(counts, 0, mesh.counts, 0, counts.length);
		int total = 0;
		for (int count : counts) {
			total += count;
		}
		if (total == 0) {
			return;
		}
		orderTranslucent(mesh, cameraX, cameraY, cameraZ);
		packer.start(total, marks != null);
		var bounds = new Bounds();
		for (int group = 0; group < Mesh.GROUPS; group++) {
			int count = counts[group];
			if (count == 0) {
				continue;
			}
			bounds.include(boxes[group], count);
			int[] groupMarks = marks == null ? null : marks[group];
			if (group >= Mesh.TRANSLUCENT) {
				packer.add(quads[group], groupMarks, count);
			} else {
				mesh.counts[group] = packer.add(quads[group], boxes[group], groupMarks, count, group % Quads.SIDES);
			}
		}
		Arrays.fill(counts, 0);
		mesh.total = packer.length;
		mesh.quads = copy(packer.quads, mesh.total * Quads.INTS);
		mesh.boxes = copy(packer.boxes, 2 * mesh.opaque());
		mesh.marks = marks == null ? null : copy(packer.marks, mesh.total);
		mesh.low = bounds.low();
		mesh.high = bounds.high();
	}

	private void orderTranslucent(Mesh mesh, float cameraX, float cameraY, float cameraZ) {
		int count = counts[Mesh.TRANSLUCENT];
		int[] blended = quads[Mesh.TRANSLUCENT];
		if (count > 1 && TranslucentOrder.dependsOnCamera(blended, count)) {
			mesh.sortable = Arrays.copyOf(blended, count * Quads.INTS);
			var order = TranslucentOrder.sort(mesh.sortable, blended, count, cameraX, cameraY, cameraZ);
			if (marks != null) {
				mesh.sortableMarks = Arrays.copyOf(marks[Mesh.TRANSLUCENT], count);
				System.arraycopy(TranslucentOrder.sort(mesh.sortableMarks, order), 0, marks[Mesh.TRANSLUCENT], 0, count);
			}
		} else if (count > 0 && marks != null) {
			mesh.up = TranslucentOrder.upFirst(blended, marks[Mesh.TRANSLUCENT], count);
		}
	}

	private static ByteBuffer copy(int[] data, int length) {
		var copy = MemoryUtil.memAlloc(4 * length);
		copy.asIntBuffer().put(data, 0, length);
		return copy;
	}

	/** Smallest box around all quads, rounded outwards from 1/32 to quarters of a block. */
	private static final class Bounds {
		private int lowX = 1023;
		private int lowY = 1023;
		private int lowZ = 1023;
		private int highX;
		private int highY;
		private int highZ;

		void include(int[] boxes, int count) {
			for (int i = 0; i < count; i++) {
				int low = boxes[2 * i];
				int high = boxes[2 * i + 1];
				lowX = Math.min(lowX, low & 1023);
				lowY = Math.min(lowY, low >> 10 & 1023);
				lowZ = Math.min(lowZ, low >> 20 & 1023);
				highX = Math.max(highX, high & 1023);
				highY = Math.max(highY, high >> 10 & 1023);
				highZ = Math.max(highZ, high >> 20 & 1023);
			}
		}

		int low() {
			return lowX >> 3 | lowY >> 3 << 8 | lowZ >> 3 << 16;
		}

		int high() {
			return highX + 7 >> 3 | highY + 7 >> 3 << 8 | highZ + 7 >> 3 << 16;
		}
	}
}
