package de.raindancer118.damascium.looks;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;

/** What a quad looks like, apart from its shape. The colours of its corners come from its texture and its block only. */
final class Paint {
	private Paint() {}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.sprite();
	}

	static int tint(BakedQuad quad) {
		return quad.tintIndex();
	}

	/** @return whether its side makes it darker */
	static boolean isShaded(BakedQuad quad) {
		return quad.shade();
	}

	/**
	 * @param places on the texture, for each corner
	 * @param light the side it gets its light from
	 */
	static BakedQuad quad(Vector3fc[] corners, long[] places, Direction light, TextureAtlasSprite sprite, int tint, boolean isShaded) {
		return quad(corners, places, light, sprite, tint, isShaded, 0);
	}

	/** Has the same colour and light as another one. */
	static BakedQuad like(BakedQuad quad, Vector3fc[] corners, long[] places, Direction light, TextureAtlasSprite sprite) {
		return quad(corners, places, light, sprite, quad.tintIndex(), quad.shade(), quad.lightEmission());
	}

	private static BakedQuad quad(Vector3fc[] corners, long[] places, Direction light, TextureAtlasSprite sprite, int tint,
			boolean isShaded,
			int emission) {
		return new BakedQuad(corners[0], corners[1], corners[2], corners[3], places[0], places[1], places[2], places[3], tint, light,
				sprite,
				isShaded, emission);
	}
}
