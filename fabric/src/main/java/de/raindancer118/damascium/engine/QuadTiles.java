package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Says how many quads a picture can show at most, long before the graphics card finds out how many it does. It only looks at cubes of many
 * sections, so that asking in every frame costs next to nothing. See docs/PROOF.md, lemma 52.
 */
final class QuadTiles {
	/** A cube has so many sections along each side, as a power of two. */
	private static final int SHIFT = 2;
	private static final int GROUPS = Layer.OPAQUE * Quads.SIDES;
	/** In blocks. What rounding may do is far less. */
	private static final float MARGIN = 0.25F;
	/** As in depth.glsl, with something on top. */
	private static final float MORE_SHIFT = 1.03F;

	private final DrawTable table;
	private final Long2IntOpenHashMap places = new Long2IntOpenHashMap();
	private int count;
	private long[] keys = new long[64];
	private int[] sections = new int[64];
	/** Per cube the corners of a box around everything in it, in blocks. It only grows until the cube is empty. */
	private int[] boxes = new int[64 * 6];
	private int[] quads = new int[64 * GROUPS];
	private final int[] most = new int[Layer.OPAQUE];

	QuadTiles(DrawTable table) {
		this.table = table;
		places.defaultReturnValue(-1);
	}

	/** Counts a section that the table has just learned about. */
	void add(int id) {
		if (isEmpty(id)) {
			return;
		}
		long key = key(id);
		int at = places.get(key);
		if (at < 0) {
			at = open(key);
		}
		sections[at]++;
		account(at, id, 1);
		int low = table.low(id);
		int high = table.high(id);
		int box = 6 * at;
		boxes[box] = Math.min(boxes[box], table.x(id) - 8 + (low & 0xFF) / 4);
		boxes[box + 1] = Math.min(boxes[box + 1], table.y(id) - 8 + (low >> 8 & 0xFF) / 4);
		boxes[box + 2] = Math.min(boxes[box + 2], table.z(id) - 8 + (low >> 16 & 0xFF) / 4);
		boxes[box + 3] = Math.max(boxes[box + 3], table.x(id) - 8 + ((high & 0xFF) + 3) / 4);
		boxes[box + 4] = Math.max(boxes[box + 4], table.y(id) - 8 + ((high >> 8 & 0xFF) + 3) / 4);
		boxes[box + 5] = Math.max(boxes[box + 5], table.z(id) - 8 + ((high >> 16 & 0xFF) + 3) / 4);
	}

	/** Before the table forgets a section or learns something else about it. */
	void remove(int id) {
		if (isEmpty(id)) {
			return;
		}
		int at = places.get(key(id));
		account(at, id, -1);
		if (--sections[at] == 0) {
			close(at);
		}
	}

	/** What nobody has to count. */
	private boolean isEmpty(int id) {
		return table.start(DrawTable.groups(id, 0)) == table.start(DrawTable.groups(id, 0) + GROUPS);
	}

	private long key(int id) {
		int blocks = 4 + SHIFT;
		return (long) (table.x(id) >> blocks) << 40 ^ (table.z(id) >> blocks & 0xFFFFFFFL) << 12 ^ table.y(id) >> blocks & 0xFFF;
	}

	private void account(int at, int id, int sign) {
		int group = DrawTable.groups(id, 0);
		for (int i = 0; i < GROUPS; i++) {
			quads[at * GROUPS + i] += sign * (table.start(group + i + 1) - table.start(group + i));
		}
	}

	private int open(long key) {
		if (count == keys.length) {
			keys = Arrays.copyOf(keys, 2 * count);
			sections = Arrays.copyOf(sections, 2 * count);
			boxes = Arrays.copyOf(boxes, 2 * count * 6);
			quads = Arrays.copyOf(quads, 2 * count * GROUPS);
		}
		keys[count] = key;
		sections[count] = 0;
		Arrays.fill(boxes, 6 * count, 6 * count + 3, Integer.MAX_VALUE);
		Arrays.fill(boxes, 6 * count + 3, 6 * count + 6, Integer.MIN_VALUE);
		Arrays.fill(quads, count * GROUPS, (count + 1) * GROUPS, 0);
		places.put(key, count);
		return count++;
	}

	/** The last one takes its place. */
	private void close(int at) {
		places.remove(keys[at]);
		int last = --count;
		if (at != last) {
			keys[at] = keys[last];
			sections[at] = sections[last];
			System.arraycopy(boxes, 6 * last, boxes, 6 * at, 6);
			System.arraycopy(quads, last * GROUPS, quads, at * GROUPS, GROUPS);
			places.put(keys[at], at);
		}
	}

	/**
	 * @param planes around the view, from the camera
	 * @param eye from the camera, see {@link CameraPrecision#eye}
	 * @param shift how many blocks a shader pack may shift the picture for each block of distance
	 * @return for each opaque layer. The next call writes over it
	 */
	int[] most(Vector4f[] planes, Vec3 camera, Vector3f eye, SectionsInView.Movement movement, float shift) {
		Arrays.fill(most, 0);
		float reach = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			reach = Math.max(reach, movement.reach(layer));
		}
		for (int at = 0; at < count; at++) {
			int box = 6 * at;
			float lowX = (float) (boxes[box] - camera.x);
			float lowY = (float) (boxes[box + 1] - camera.y);
			float lowZ = (float) (boxes[box + 2] - camera.z);
			float highX = (float) (boxes[box + 3] - camera.x);
			float highY = (float) (boxes[box + 4] - camera.y);
			float highZ = (float) (boxes[box + 5] - camera.z);
			float spare = MARGIN + reach;
			if (shift > 0) {
				float away = Math.max(-lowX, highX) + Math.max(-lowY, highY) + Math.max(-lowZ, highZ);
				spare += shift * MORE_SHIFT * (away + 2 * reach + 1);
			}
			lowX -= spare;
			lowY -= spare;
			lowZ -= spare;
			highX += spare;
			highY += spare;
			highZ += spare;
			if (ViewFrustum.touches(planes, planes.length, lowX, lowY, lowZ, highX, highY, highZ)) {
				addFacing(at, lowX, lowY, lowZ, highX, highY, highZ, eye, movement);
			}
		}
		return most;
	}

	/** Leaves out sides that face away for the whole cube. */
	private void addFacing(int at, float lowX, float lowY, float lowZ, float highX, float highY, float highZ, Vector3f eye,
			SectionsInView.Movement movement) {
		float awayX = Math.max(-lowX, highX) + Math.abs(eye.x);
		float awayY = Math.max(-lowY, highY) + Math.abs(eye.y);
		float awayZ = Math.max(-lowZ, highZ) + Math.abs(eye.z);
		float edge = SectionsInView.EDGE_ON + SectionsInView.GRAZING * (awayX * awayX + awayY * awayY + awayZ * awayZ);
		float turnsUpTo = movement.turnsWithin() + SectionsInView.BEHIND;
		awayX = Math.min(awayX, turnsUpTo);
		awayY = Math.min(awayY, turnsUpTo);
		awayZ = Math.min(awayZ, turnsUpTo);
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			float tilt = movement.tilt(layer);
			int facing = SectionsInView.facing(lowX, lowY, lowZ, highX, highY, highZ, eye, edge + tilt * (awayY + awayZ),
					edge + tilt * (awayX + awayZ), edge + tilt * (awayX + awayY));
			for (int side = 0; side < Quads.SIDES; side++) {
				most[layer] += (facing >> side & 1) * quads[(at * Layer.OPAQUE + layer) * Quads.SIDES + side];
			}
		}
	}
}
