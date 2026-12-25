package de.raindancer118.damascium.looks;

import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Makes quads for models, from others or from nothing. Lengths are in blocks. */
final class Cards {
	static final int WHITE = -1;
	/** Of one corner in {@link BakedQuad#getVertices}. */
	private static final int INTS = 8;
	private static final int COLOR = 3;
	private static final int U = 4;
	private static final int V = 5;
	/** Only NeoForge keeps one, and takes that of the side for 0. */
	private static final int NORMAL = 7;
	private static final int CORNERS = 4;

	/** Part of a texture, as shares of its width and height. */
	record Patch(TextureAtlasSprite sprite, float left, float top, float right, float bottom) {
		static Patch all(TextureAtlasSprite sprite) {
			return new Patch(sprite, 0, 0, 1, 1);
		}

		/** @param corner in the order of {@link #front} */
		private float u(int corner) {
			return sprite.getU(corner < 2 ? left : right);
		}

		private float v(int corner) {
			return sprite.getV(corner == 0 || corner == 3 ? top : bottom);
		}
	}

	private Cards() {}

	/**
	 * @param corners top left, bottom left, bottom right and top right, seen from the front
	 * @param light the side it gets its light from
	 */
	static BakedQuad front(Vector3f[] corners, Patch patch, int color, int tint, Direction light, boolean isShaded) {
		int[] data = new int[CORNERS * INTS];
		for (int i = 0; i < CORNERS; i++) {
			put(data, i, corners[i], patch.u(i), patch.v(i), color);
		}
		return new BakedQuad(data, tint, light, patch.sprite, isShaded);
	}

	/** @return the same seen from the other side */
	static BakedQuad back(BakedQuad quad, Direction light) {
		int[] data = quad.getVertices();
		int[] turned = new int[data.length];
		for (int i = 0; i < CORNERS; i++) {
			System.arraycopy(data, (CORNERS - 1 - i) * INTS, turned, i * INTS, INTS);
		}
		return new BakedQuad(turned, quad.getTintIndex(), light, quad.getSprite(), quad.isShade());
	}

	static List<BakedQuad> bothSides(Vector3f[] corners, Patch patch, int tint, Direction light, boolean isShaded) {
		var front = front(corners, patch, WHITE, tint, light, isShaded);
		return List.of(front, back(front, light));
	}

	/** @param move may change what it gets */
	static BakedQuad moved(BakedQuad quad, UnaryOperator<Vector3f> move) {
		int[] data = quad.getVertices().clone();
		for (int i = 0; i < CORNERS; i++) {
			put(data, i, move.apply(corner(quad, i)));
			data[i * INTS + NORMAL] = 0;
		}
		return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
	}

	/** @return the same with another texture. The patch takes the place of the whole old one */
	static BakedQuad painted(BakedQuad quad, Patch patch) {
		var old = quad.getSprite();
		int[] data = quad.getVertices().clone();
		for (int i = 0; i < CORNERS; i++) {
			float across = share(u(quad, i), old.getU0(), old.getU1());
			float down = share(v(quad, i), old.getV0(), old.getV1());
			data[i * INTS + U] = Float.floatToRawIntBits(patch.sprite.getU(patch.left + (patch.right - patch.left) * across));
			data[i * INTS + V] = Float.floatToRawIntBits(patch.sprite.getV(patch.top + (patch.bottom - patch.top) * down));
		}
		return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), patch.sprite, quad.isShade());
	}

	/** Shortens a quad from its upper end, and takes the lower end from its texture instead, so flames keep their tips. */
	static BakedQuad lowered(BakedQuad quad, float height) {
		int[] data = quad.getVertices().clone();
		int[] byHeight = byHeight(quad);
		for (int i = 0; i < CORNERS / 2; i++) {
			int low = byHeight[i];
			// The other one of the two is on the opposite side
			int high = Math.abs(low - byHeight[2]) == 2 ? byHeight[3] : byHeight[2];
			var bottom = corner(quad, low);
			put(data, high, corner(quad, high).sub(bottom).mul(height).add(bottom));
			data[low * INTS + U] = Float.floatToRawIntBits(u(quad, high) + (u(quad, low) - u(quad, high)) * height);
			data[low * INTS + V] = Float.floatToRawIntBits(v(quad, high) + (v(quad, low) - v(quad, high)) * height);
		}
		return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade());
	}

	/** @return the corners by their height, the lowest first */
	private static int[] byHeight(BakedQuad quad) {
		return IntStream.range(0, CORNERS).boxed().sorted(Comparator.comparing(i -> corner(quad, i).y)).mapToInt(i -> i).toArray();
	}

	static Vector3f corner(BakedQuad quad, int i) {
		int[] data = quad.getVertices();
		return new Vector3f(Float.intBitsToFloat(data[i * INTS]), Float.intBitsToFloat(data[i * INTS + 1]),
				Float.intBitsToFloat(data[i * INTS + 2]));
	}

	static Vector3f middle(BakedQuad quad) {
		var sum = new Vector3f();
		for (int i = 0; i < CORNERS; i++) {
			sum.add(corner(quad, i));
		}
		return sum.div(CORNERS);
	}

	/** @return whether all of it is at the same height */
	static boolean isFlat(BakedQuad quad) {
		return lowest(quad) == highest(quad);
	}

	static float lowest(BakedQuad quad) {
		return corner(quad, byHeight(quad)[0]).y;
	}

	static float highest(BakedQuad quad) {
		return corner(quad, byHeight(quad)[CORNERS - 1]).y;
	}

	private static float u(BakedQuad quad, int i) {
		return Float.intBitsToFloat(quad.getVertices()[i * INTS + U]);
	}

	private static float v(BakedQuad quad, int i) {
		return Float.intBitsToFloat(quad.getVertices()[i * INTS + V]);
	}

	private static float share(float value, float from, float to) {
		return Math.clamp((value - from) / (to - from), 0, 1);
	}

	private static void put(int[] data, int i, Vector3f at, float u, float v, int color) {
		put(data, i, at);
		data[i * INTS + COLOR] = color;
		data[i * INTS + U] = Float.floatToRawIntBits(u);
		data[i * INTS + V] = Float.floatToRawIntBits(v);
	}

	private static void put(int[] data, int i, Vector3f at) {
		data[i * INTS] = Float.floatToRawIntBits(at.x);
		data[i * INTS + 1] = Float.floatToRawIntBits(at.y);
		data[i * INTS + 2] = Float.floatToRawIntBits(at.z);
	}
}
