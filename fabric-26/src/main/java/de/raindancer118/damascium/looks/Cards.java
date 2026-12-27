package de.raindancer118.damascium.looks;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/** Makes quads for models, from others or from nothing. Lengths are in blocks. */
final class Cards {
	private static final int CORNERS = 4;
	/** More than what is lost when a model is turned. */
	private static final float ALMOST = 1.0E-3F;

	/** Part of a texture, as shares of its width and height. */
	record Patch(TextureAtlasSprite sprite, float left, float top, float right, float bottom) {
		static Patch all(TextureAtlasSprite sprite) {
			return new Patch(sprite, 0, 0, 1, 1);
		}

		/** @param corner in the order of {@link #front} */
		private long place(int corner) {
			return UVPair.pack(sprite.getU(corner < 2 ? left : right), sprite.getV(corner == 0 || corner == 3 ? top : bottom));
		}
	}

	private Cards() {}

	/** @return textures of one colour, for one that is like 0xAABBGGRR. Quads have none of their own */
	static IntFunction<TextureAtlasSprite> inks(TextureAtlas atlas) {
		return color -> {
			var name = color == -1 ? "white" : (color & 255) > 127 ? "red" : "black";
			return atlas.getSprite(Identifier.withDefaultNamespace("block/" + name + "_concrete"));
		};
	}

	/**
	 * @param corners top left, bottom left, bottom right and top right, seen from the front
	 * @param light the side it gets its light from
	 */
	static BakedQuad front(Vector3f[] corners, Patch patch, int tint, Direction light, boolean isShaded) {
		var places = IntStream.range(0, CORNERS).mapToLong(patch::place).toArray();
		return Paint.quad(corners, places, light, patch.sprite, tint, isShaded);
	}

	/** @return the same seen from the other side */
	static BakedQuad back(BakedQuad quad, Direction light) {
		var corners = new Vector3f[CORNERS];
		var places = new long[CORNERS];
		for (int i = 0; i < CORNERS; i++) {
			corners[i] = corner(quad, CORNERS - 1 - i);
			places[i] = quad.packedUV(CORNERS - 1 - i);
		}
		return Paint.like(quad, corners, places, light, Paint.sprite(quad));
	}

	static List<BakedQuad> bothSides(Vector3f[] corners, Patch patch, int tint, Direction light, boolean isShaded) {
		var front = front(corners, patch, tint, light, isShaded);
		return List.of(front, back(front, light));
	}

	/** @param move may change what it gets */
	static BakedQuad moved(BakedQuad quad, UnaryOperator<Vector3f> move) {
		var corners = corners(quad);
		for (int i = 0; i < CORNERS; i++) {
			corners[i] = move.apply(corners[i]);
		}
		return Paint.like(quad, corners, places(quad), quad.direction(), Paint.sprite(quad));
	}

	/** @return the same with another texture. The patch takes the place of the whole old one */
	static BakedQuad painted(BakedQuad quad, Patch patch) {
		var old = Paint.sprite(quad);
		var places = places(quad);
		for (int i = 0; i < CORNERS; i++) {
			float across = share(u(quad, i), old.getU0(), old.getU1());
			float down = share(v(quad, i), old.getV0(), old.getV1());
			places[i] = UVPair.pack(patch.sprite.getU(patch.left + (patch.right - patch.left) * across),
					patch.sprite.getV(patch.top + (patch.bottom - patch.top) * down));
		}
		return Paint.like(quad, corners(quad), places, quad.direction(), patch.sprite);
	}

	/** @return the corners by their height, the lowest first */
	private static int[] byHeight(BakedQuad quad) {
		return IntStream.range(0, CORNERS).boxed().sorted(Comparator.comparing(i -> quad.position(i).y())).mapToInt(i -> i).toArray();
	}

	static Vector3f corner(BakedQuad quad, int i) {
		return new Vector3f(quad.position(i));
	}

	private static Vector3f[] corners(BakedQuad quad) {
		return IntStream.range(0, CORNERS).mapToObj(i -> corner(quad, i)).toArray(Vector3f[]::new);
	}

	private static long[] places(BakedQuad quad) {
		return IntStream.range(0, CORNERS).mapToLong(quad::packedUV).toArray();
	}

	static Vector3f middle(BakedQuad quad) {
		var sum = new Vector3f();
		for (int i = 0; i < CORNERS; i++) {
			sum.add(quad.position(i));
		}
		return sum.div(CORNERS);
	}

	/** @return whether all of it is at the same height */
	static boolean isFlat(BakedQuad quad) {
		return lowest(quad) == highest(quad);
	}

	static float lowest(BakedQuad quad) {
		return quad.position(byHeight(quad)[0]).y();
	}

	static float highest(BakedQuad quad) {
		return quad.position(byHeight(quad)[CORNERS - 1]).y();
	}

	/** @return whether its top is right above its bottom */
	static boolean isUpright(BakedQuad quad) {
		var bottom = quad.position(1);
		var top = quad.position(0);
		return Math.abs(top.x() - bottom.x()) + Math.abs(top.z() - bottom.z()) < ALMOST;
	}

	/** @return how high all of the texture would be, even if the quad only shows a part of it */
	static float textureHeight(BakedQuad quad) {
		var sprite = Paint.sprite(quad);
		return corner(quad, 0).distance(corner(quad, 1)) * (sprite.getV1() - sprite.getV0()) / Math.abs(v(quad, 1) - v(quad, 0));
	}

	/** @return where a corner is in the atlas */
	static float u(BakedQuad quad, int i) {
		return UVPair.unpackU(quad.packedUV(i));
	}

	static float v(BakedQuad quad, int i) {
		return UVPair.unpackV(quad.packedUV(i));
	}

	private static float share(float value, float from, float to) {
		return Math.clamp((value - from) / (to - from), 0, 1);
	}
}
