package de.raindancer118.damascium.looks;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;

/** What a quad looks like, apart from its shape. The colours of its corners come from its texture and its block only. */
final class Paint {
	private Paint() {}

	static TextureAtlasSprite sprite(BakedQuad quad) {
		return quad.materialInfo().sprite();
	}

	static int tint(BakedQuad quad) {
		return quad.materialInfo().tintIndex();
	}

	/** @return whether its side makes it darker */
	static boolean isShaded(BakedQuad quad) {
		return quad.materialInfo().shadeDirectionOverride() == null;
	}

	/**
	 * @param places on the texture, for each corner
	 * @param light the side it gets its light from
	 */
	static BakedQuad quad(Vector3fc[] corners, long[] places, Direction light, TextureAtlasSprite sprite, int tint, boolean isShaded) {
		return quad(corners, places, light, material(sprite, tint, isShaded, 0));
	}

	/** Has the same colour and light as another one. */
	static BakedQuad like(BakedQuad quad, Vector3fc[] corners, long[] places, Direction light, TextureAtlasSprite sprite) {
		var old = quad.materialInfo();
		return quad(corners, places, light,
				sprite == old.sprite() ? old : material(sprite, old.tintIndex(), isShaded(quad), old.lightEmission()));
	}

	private static BakedQuad quad(Vector3fc[] corners, long[] places, Direction light, BakedQuad.MaterialInfo material) {
		return new BakedQuad(corners[0], corners[1], corners[2], corners[3], places[0], places[1], places[2], places[3], light, material);
	}

	private static BakedQuad.MaterialInfo material(TextureAtlasSprite sprite, int tint, boolean isShaded, int emission) {
		return BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false), sprite.contents().transparency(), tint,
				isShaded ? null : Direction.UP, emission);
	}
}
