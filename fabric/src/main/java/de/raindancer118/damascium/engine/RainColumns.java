package de.raindancer118.damascium.engine;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** Reads what Minecraft wrote for rain and snow: one standing rectangle for every column of blocks. See docs/PROOF.md, lemma 35. */
final class RainColumns {
	/**
	 * Of an entry: left x, top, left z, picture at the top; right x, bottom, right z, picture at the bottom; picture at the left and right,
	 * and the tile; colour, light.
	 */
	static final int BYTES = 56;
	private static final int CORNER = 28;
	private static final int MOST_ACROSS = 3;
	private static final int MOST_DOWN = 9;
	/** In blocks. Far more than anything here is rounded by. */
	private static final float SLACK = 0.01F;

	private static final Vector4f[] PLANES = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f(),
		new Vector4f()};
	private static final Curtain CURTAIN = new Curtain();

	private RainColumns() {}

	/** @param view from around the camera to the screen */
	static void look(Matrix4f view) {
		for (int i = 0; i < 6; i++) {
			view.frustumPlane(i, PLANES[i]);
		}
	}

	/**
	 * @param x and z the middle of a column of blocks, and everything seen from the camera.
	 * @return false if nothing between those heights can be in view, whichever way the curtain hangs
	 */
	static boolean isInView(float x, float z, float lowest, float highest) {
		for (var plane : PLANES) {
			float reach = (float) Math.sqrt(plane.x * plane.x + plane.z * plane.z) / 2;
			if (plane.x * x + plane.z * z + plane.w + reach + Math.max(plane.y * lowest, plane.y * highest) + SLACK < 0) {
				return false;
			}
		}
		return true;
	}

	/** @return how many bytes the entries of so many curtains take at most */
	static long most(int curtains) {
		return (long) curtains * MOST_ACROSS * MOST_DOWN * BYTES;
	}

	/**
	 * @param mesh in the format of particles
	 * @param view from the space of the mesh to the screen
	 * @param to gets an entry for every part of a curtain in view that shows the picture once
	 * @return how many, or -1 if there is something else in the mesh
	 */
	static int read(long mesh, int curtains, Matrix4f view, long to) {
		look(view);
		int count = 0;
		for (long at = mesh, end = mesh + (long) curtains * 4 * CORNER; at < end; at += 4 * CORNER) {
			if (isNowhere(at)) {
				continue;
			}
			if (!isUpright(at) || !CURTAIN.read(at)) {
				return -1;
			}
			if (CURTAIN.isInView()) {
				count += CURTAIN.write(to + (long) count * BYTES);
			}
		}
		return count;
	}

	/** One of the rectangles. */
	private static final class Curtain {
		/** Two opposite corners in the world. */
		private float x0;
		private float z0;
		private float x1;
		private float z1;
		private float top;
		private float bottom;
		/** The same corners in the picture, which begins somewhere in the first tile. */
		private float left;
		private float right;
		private float upper;
		private float lower;
		/** What of it can be in view. */
		private float highest;
		private float lowest;
		/** Colour and light. */
		private long painted;

		/** @return false if this is none of Minecraft's */
		boolean read(long at) {
			long rightTop = at + CORNER;
			long leftBottom = at + 3 * CORNER;
			// Where the picture repeats does not matter
			float across = (float) Math.floor(f(at, 12));
			float down = (float) Math.floor(f(at, 16));
			left = f(at, 12) - across;
			right = f(rightTop, 12) - across;
			upper = f(at, 16) - down;
			lower = f(leftBottom, 16) - down;
			x0 = f(at, 0);
			z0 = f(at, 8);
			x1 = f(rightTop, 0);
			z1 = f(rightTop, 8);
			top = f(at, 4);
			bottom = f(leftBottom, 4);
			painted = MemoryUtil.memGetLong(at + 20);
			return left < right && right <= MOST_ACROSS && upper < lower && lower <= MOST_DOWN;
		}

		/** Finds out how much of its height can be in view. */
		boolean isInView() {
			highest = top;
			lowest = bottom;
			for (var plane : PLANES) {
				float inside = Math.max(plane.x * x0 + plane.z * z0, plane.x * x1 + plane.z * z1) + plane.w + SLACK;
				if (plane.y > 0) {
					lowest = Math.max(lowest, -inside / plane.y);
				} else if (plane.y < 0) {
					highest = Math.min(highest, -inside / plane.y);
				} else if (inside < 0) {
					return false;
				}
			}
			return lowest < highest;
		}

		/** @return how many entries it took */
		int write(long to) {
			float perBlock = (lower - upper) / (top - bottom);
			int firstDown = Math.max(0, (int) Math.floor(upper + (top - highest) * perBlock - SLACK));
			int endDown = Math.min((int) Math.ceil(lower), (int) Math.ceil(upper + (top - lowest) * perBlock + SLACK));
			int endAcross = (int) Math.ceil(right);
			int count = 0;
			for (int tileDown = firstDown; tileDown < endDown; tileDown++) {
				for (int tileAcross = 0; tileAcross < endAcross; tileAcross++) {
					put(to, x0, top, z0, upper);
					put(to + 16, x1, bottom, z1, lower);
					put(to + 32, left, right, tileAcross, tileDown);
					MemoryUtil.memPutLong(to + 48, painted);
					to += BYTES;
					count++;
				}
			}
			return count;
		}
	}

	/** Minecraft divides 0 by 0 for the column around the camera, and the card draws nothing there. */
	private static boolean isNowhere(long at) {
		return Float.isNaN(f(at, 0)) && Float.isNaN(f(at + CORNER, 0)) && Float.isNaN(f(at + 2 * CORNER, 0))
				&& Float.isNaN(f(at + 3 * CORNER, 0));
	}

	/** Left top, right top, right bottom, left bottom, with one colour and one light. */
	private static boolean isUpright(long at) {
		long rightTop = at + CORNER;
		long rightBottom = at + 2 * CORNER;
		long leftBottom = at + 3 * CORNER;
		long painted = MemoryUtil.memGetLong(at + 20);
		return f(at, 0) == f(leftBottom, 0) && f(at, 8) == f(leftBottom, 8) && f(rightTop, 0) == f(rightBottom, 0)
				&& f(rightTop, 8) == f(rightBottom, 8)
				&& f(at, 4) == f(rightTop, 4) && f(leftBottom, 4) == f(rightBottom, 4) && f(at, 4) > f(leftBottom, 4)
				&& f(at, 12) == f(leftBottom, 12) && f(rightTop, 12) == f(rightBottom, 12) && f(at, 16) == f(rightTop, 16)
				&& f(leftBottom, 16) == f(rightBottom, 16)
				&& painted == MemoryUtil.memGetLong(rightTop + 20) && painted == MemoryUtil.memGetLong(rightBottom + 20)
				&& painted == MemoryUtil.memGetLong(leftBottom + 20);
	}

	private static float f(long corner, int offset) {
		return MemoryUtil.memGetFloat(corner + offset);
	}

	private static void put(long to, float x, float y, float z, float w) {
		MemoryUtil.memPutFloat(to, x);
		MemoryUtil.memPutFloat(to + 4, y);
		MemoryUtil.memPutFloat(to + 8, z);
		MemoryUtil.memPutFloat(to + 12, w);
	}
}
