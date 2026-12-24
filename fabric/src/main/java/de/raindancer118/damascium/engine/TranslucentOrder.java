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

	/**
	 * Puts the quads of a level surface that face up before those that face down, in the same order otherwise. Nobody sees both
	 * at once, so only the ones on the side of the camera have to be drawn.
	 *
	 * @param marks something that belongs to each quad
	 * @return how many face up, or -1 if there is anything else, then nothing is moved
	 */
	static int upFirst(int[] quads, int[] marks, int count) {
		int up = 0;
		for (int at = 0; at < count * Quads.INTS; at += Quads.INTS) {
			int side = Quads.side(quads, at);
			if (side != Quads.UP && side != Quads.DOWN || Quads.y(quads, at) != Quads.y(quads, 0)) {
				return -1;
			}
			up += side == Quads.UP ? 1 : 0;
		}
		int[] down = new int[(count - up) * Quads.INTS];
		int[] downMarks = new int[count - up];
		int ups = 0;
		int downs = 0;
		for (int i = 0; i < count; i++) {
			boolean isUp = Quads.side(quads, i * Quads.INTS) == Quads.UP;
			int to = isUp ? ups++ : downs++;
			System.arraycopy(quads, i * Quads.INTS, isUp ? quads : down, to * Quads.INTS, Quads.INTS);
			(isUp ? marks : downMarks)[to] = marks[i];
		}
		System.arraycopy(down, 0, quads, up * Quads.INTS, down.length);
		System.arraycopy(downMarks, 0, marks, up, downMarks.length);
		return up;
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
