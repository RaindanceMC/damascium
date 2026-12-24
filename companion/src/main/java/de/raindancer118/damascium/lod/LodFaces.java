package de.raindancer118.damascium.lod;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.ByteBuffer;

/**
 * Which stretches of a DH vertex buffer face which way. DH writes its quads grouped by direction but draws them all; knowing the groups
 * lets us leave out the ones the GPU would cull as back faces anyway.
 */
public final class LodFaces {
	/** Moves vertices sideways by 0.01 blocks and fluids down by less than one, so a face this close to edge-on stays. */
	private static final double MARGIN = 1;
	private static final int UNSORTED = 6;

	private final int[] facing;
	private final int[] firstQuad;
	private final int[] planeMin;
	private final int[] planeMax;
	private final int quads;
	final int minX;
	final int minY;
	final int minZ;
	final int maxX;
	final int maxY;
	final int maxZ;

	private LodFaces(IntArrayList groups, int quads, int[] low, int[] high) {
		int count = groups.size() / 4;
		facing = new int[count];
		firstQuad = new int[count];
		planeMin = new int[count];
		planeMax = new int[count];
		for (int i = 0; i < count; i++) {
			facing[i] = groups.getInt(i * 4);
			firstQuad[i] = groups.getInt(i * 4 + 1);
			planeMin[i] = groups.getInt(i * 4 + 2);
			planeMax[i] = groups.getInt(i * 4 + 3);
		}
		this.quads = quads;
		minX = low[0];
		minY = low[1];
		minZ = low[2];
		maxX = high[0];
		maxY = high[1];
		maxZ = high[2];
	}

	public static LodFaces scan(ByteBuffer vertices, int stride) {
		int start = vertices.position();
		int quads = vertices.remaining() / (stride * 4);
		var groups = new IntArrayList();
		int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
		int[] high = {0, 0, 0};
		int[] corner = new int[9];
		int current = -1;
		for (int quad = 0; quad < quads; quad++) {
			int at = start + quad * stride * 4;
			for (int vertex = 0; vertex < 4; vertex++) {
				for (int axis = 0; axis < 3; axis++) {
					int value = vertices.getShort(at + vertex * stride + axis * 2) & 0xFFFF;
					low[axis] = Math.min(low[axis], value);
					high[axis] = Math.max(high[axis], value);
					if (vertex < 3) {
						corner[vertex * 3 + axis] = value;
					}
				}
			}
			int normal = vertices.get(at + 13);
			int axis = axis(normal);
			int plane = corner[axis];
			int last = vertices.getShort(at + 3 * stride + axis * 2) & 0xFFFF;
			boolean box = isBoxFace(corner, normal, axis) && last == plane && !isModel(vertices, at, stride);
			int direction = box ? normal : UNSORTED;
			int group = groups.size() - 4;
			if (direction != current) {
				current = direction;
				groups.add(direction);
				groups.add(quad);
				groups.add(plane);
				groups.add(plane);
			} else {
				groups.set(group + 2, Math.min(groups.getInt(group + 2), plane));
				groups.set(group + 3, Math.max(groups.getInt(group + 3), plane));
			}
		}
		return new LodFaces(groups, quads, low, high);
	}

	/** Normals come as down, up, north, south, west, east. */
	private static int axis(int normal) {
		return normal < 2 ? 1 : normal < 4 ? 2 : 0;
	}

	private static boolean isBoxFace(int[] c, int normal, int axis) {
		if (normal < 0 || normal > 5 || c[axis] != c[3 + axis] || c[axis] != c[6 + axis]) {
			return false;
		}
		int u = (axis + 1) % 3;
		int v = (axis + 2) % 3;
		long winding = (long) (c[3 + u] - c[u]) * (c[6 + v] - c[v]) - (long) (c[3 + v] - c[v]) * (c[6 + u] - c[u]);
		return (normal & 1) == 1 ? winding > 0 : winding < 0;
	}

	/** The 24 byte format marks quads from block models, whose real corners sit between the whole-block positions. */
	private static boolean isModel(ByteBuffer vertices, int at, int stride) {
		return stride > 16 && (vertices.get(at + 19) & 1) != 0;
	}

	/**
	 * Writes (first quad, quad count) pairs for everything the camera can see the front of.
	 *
	 * @param x camera position in the coordinates of this buffer
	 * @return number of pairs
	 */
	public int visibleRuns(double x, double y, double z, int[] out) {
		int runs = 0;
		int end = -1;
		for (int i = 0; i < facing.length; i++) {
			int next = i + 1 < facing.length ? firstQuad[i + 1] : quads;
			if (!faces(i, x, y, z)) {
				continue;
			}
			if (end == firstQuad[i]) {
				out[runs * 2 - 1] += next - firstQuad[i];
			} else {
				out[runs * 2] = firstQuad[i];
				out[runs * 2 + 1] = next - firstQuad[i];
				runs++;
			}
			end = next;
		}
		return runs;
	}

	private boolean faces(int group, double x, double y, double z) {
		int direction = facing[group];
		if (direction == UNSORTED) {
			return true;
		}
		double camera = direction < 2 ? y : direction < 4 ? z : x;
		return (direction & 1) == 1 ? camera > planeMin[group] - MARGIN : camera < planeMax[group] + MARGIN;
	}

	/** Distances the way shader packs measure them: horizontal or vertical, whichever is larger. */
	public double nearest(double x, double y, double z) {
		return cylinder(Math.max(0, Math.max(minX - x, x - maxX)), Math.max(0, Math.max(minY - y, y - maxY)),
				Math.max(0, Math.max(minZ - z, z - maxZ)));
	}

	public double farthest(double x, double y, double z) {
		return cylinder(Math.max(maxX - x, x - minX), Math.max(maxY - y, y - minY), Math.max(maxZ - z, z - minZ));
	}

	private static double cylinder(double x, double y, double z) {
		return Math.max(Math.sqrt(x * x + z * z), y);
	}

	/** Upper bound for the pairs {@link #visibleRuns} writes. */
	public int groups() {
		return facing.length;
	}

	public int quads() {
		return quads;
	}
}
