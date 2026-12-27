package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Turns the points of a {@link Cloth} into faces with the texture of a cape. Only for the render thread. */
final class CapeMesh {
	/** The game's own cape is a whole pixel thick, which is more like a board. */
	static final float HALF_THICK = 0.28F / 16;
	private static final float TEXTURE_WIDTH = 64;
	private static final float TEXTURE_HEIGHT = 32;
	private static final Vector3f POINT = new Vector3f();

	private CapeMesh() {}

	/**
	 * The outer side, the lining, and the narrow edges between them, all with the places that the texture of a cape has for them. The first
	 * column hangs from the right shoulder, so from behind it is on the right.
	 *
	 * @param isRounded whether the light may change from one corner of a face to the next
	 */
	static void write(float[] places, float[] normals, boolean isRounded, PoseStack.Pose pose, VertexConsumer to, int light, int overlay) {
		var pen = new Pen(places, normals, isRounded, pose, to, light, overlay);
		int leftmost = Cloth.COLUMNS - 1;
		int bottom = Cloth.ROWS - 1;
		for (int row = 0; row < bottom; row++) {
			float up = 1 + 16F * row / bottom;
			float down = 1 + 16F * (row + 1) / bottom;
			int first = row * Cloth.COLUMNS;
			for (int column = 0; column < leftmost; column++) {
				float right = 10F * column / leftmost;
				float left = 10F * (column + 1) / leftmost;
				int at = first + column;
				int below = at + Cloth.COLUMNS;
				pen.side(1, at + 1, below + 1, below, at, 11 - left, up, 11 - right, down);
				pen.side(-1, at, below, below + 1, at + 1, 12 + right, up, 12 + left, down);
			}
			pen.edge(first + leftmost, -1, first + leftmost + Cloth.COLUMNS, first + leftmost - 1, 0, up, 1, down);
			pen.edge(first, 1, first + Cloth.COLUMNS, first + 1, 11, up, 12, down);
		}
		int last = bottom * Cloth.COLUMNS;
		for (int column = 0; column < leftmost; column++) {
			float right = 10F * column / leftmost;
			float left = 10F * (column + 1) / leftmost;
			pen.hem(column + 1, column, column + Cloth.COLUMNS, 11 - left, 11 - right);
			pen.hem(last + column, last + column + 1, last + column - Cloth.COLUMNS, 21 - right, 21 - left);
		}
	}

	private record Pen(float[] places, float[] normals, boolean isRounded, PoseStack.Pose pose, VertexConsumer to, int light, int overlay) {
		/** @param side 1 for the outer one, -1 for the lining */
		private void put(int point, int side, float u, float v, float normalX, float normalY, float normalZ) {
			int at = 3 * point;
			float off = side * HALF_THICK;
			to.addVertex(pose, places[at] + off * normals[at], places[at + 1] + off * normals[at + 1],
					places[at + 2] + off * normals[at + 2])
					.setColor(-1)
					.setUv(u / TEXTURE_WIDTH, v / TEXTURE_HEIGHT)
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, normalX, normalY, normalZ);
		}

		/**
		 * The corners as somebody sees them who looks at this side, from the upper left one against the clock. If it is not rounded, all
		 * have the same normal, because shader packs often take that of one corner for a whole triangle, and then both halves would be lit
		 * differently.
		 */
		void side(int side, int first, int second, int third, int fourth, float left, float up, float right, float down) {
			if (isRounded) {
				round(first, side, left, up);
				round(second, side, left, down);
				round(third, side, right, down);
				round(fourth, side, right, up);
				return;
			}
			POINT.set(0);
			addNormal(first);
			addNormal(second);
			addNormal(third);
			addNormal(fourth);
			POINT.mul(side).normalize();
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(first, side, left, up, x, y, z);
			put(second, side, left, down, x, y, z);
			put(third, side, right, down, x, y, z);
			put(fourth, side, right, up, x, y, z);
		}

		private void round(int point, int side, float u, float v) {
			int at = 3 * point;
			put(point, side, u, v, side * normals[at], side * normals[at + 1], side * normals[at + 2]);
		}

		private void addNormal(int point) {
			POINT.add(normals[3 * point], normals[3 * point + 1], normals[3 * point + 2]);
		}

		/**
		 * @param side which one is on the left for somebody who looks at the edge
		 * @param inside a neighbour, away from which the edge looks
		 */
		void edge(int upper, int side, int lower, int inside, float left, float up, float right, float down) {
			lookAwayFrom(inside, upper);
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(upper, side, left, up, x, y, z);
			put(lower, side, left, down, x, y, z);
			put(lower, -side, right, down, x, y, z);
			put(upper, -side, right, up, x, y, z);
		}

		/** The upper or lower edge. */
		void hem(int from, int next, int inside, float left, float right) {
			lookAwayFrom(inside, from);
			float x = POINT.x;
			float y = POINT.y;
			float z = POINT.z;
			put(from, -1, left, 0, x, y, z);
			put(from, 1, left, 1, x, y, z);
			put(next, 1, right, 1, x, y, z);
			put(next, -1, right, 0, x, y, z);
		}

		private void lookAwayFrom(int inside, int point) {
			POINT.set(places[3 * point] - places[3 * inside], places[3 * point + 1] - places[3 * inside + 1],
					places[3 * point + 2] - places[3 * inside + 2]).normalize();
		}
	}
}
