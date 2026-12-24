package de.raindancer118.damascium.engine;

import java.util.Arrays;

/** Orders translucent quads far to near. */
final class TranslucentOrder {
	private TranslucentOrder() {}

	/** Quads that all lie in one plane, like a lake's surface, never cover each other. */
	static boolean dependsOnCamera(int[] quads, int count) {
		int x = Quads.x(quads, 0);
		int y = Quads.y(quads, 0);
		int z = Quads.z(quads, 0);
		boolean sameX = true;
		boolean sameY = true;
		boolean sameZ = true;
		for (int at = Quads.CORNER_INTS; at < count * Quads.INTS; at += Quads.CORNER_INTS) {
			sameX &= Quads.x(quads, at) == x;
			sameY &= Quads.y(quads, at) == y;
			sameZ &= Quads.z(quads, at) == z;
		}
		return !(sameX || sameY || sameZ);
	}

	/** @return something that belongs to each quad in their new order */
	static int[] sort(int[] marks, long[] order) {
		if (marks == null) {
			return null;
		}
		int[] sorted = new int[order.length];
		for (int i = 0; i < order.length; i++) {
			sorted[i] = marks[(int) order[i]];
		}
		return sorted;
	}

	/**
	 * Sorts by the distance of the quads' centers, like Minecraft does. Equal distances keep their order.
	 *
	 * @return the new order, where each quad was in the lower half
	 */
	static long[] sort(int[] from, int[] to, int count, float cameraX, float cameraY, float cameraZ) {
		long[] order = new long[count];
		for (int i = 0; i < count; i++) {
			int at = i * Quads.INTS;
			int opposite = at + 2 * Quads.CORNER_INTS;
			float x = (Quads.position(Quads.x(from, at)) + Quads.position(Quads.x(from, opposite))) / 2 - cameraX;
			float y = (Quads.position(Quads.y(from, at)) + Quads.position(Quads.y(from, opposite))) / 2 - cameraY;
			float z = (Quads.position(Quads.z(from, at)) + Quads.position(Quads.z(from, opposite))) / 2 - cameraZ;
			// Bits of positive floats sort like the floats, inverted they sort far to near
			order[i] = (long) ~Float.floatToIntBits(x * x + y * y + z * z) << 32 | i;
		}
		Arrays.sort(order);
		for (int i = 0; i < count; i++) {
			System.arraycopy(from, (int) order[i] * Quads.INTS, to, i * Quads.INTS, Quads.INTS);
		}
		return order;
	}
}
