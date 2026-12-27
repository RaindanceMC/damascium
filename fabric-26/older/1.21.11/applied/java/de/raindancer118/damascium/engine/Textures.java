package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.SpriteGetter;

/** Where the models get theirs from. There are only the ones for blocks. */
final class Textures {
	private Textures() {}

	static SpriteGetter materials(SpriteLoader.Preparations atlas) {
		return new SpriteGetter() {
			@Override
			public TextureAtlasSprite get(Material material, ModelDebugName name) {
				var sprite = atlas.getSprite(material.texture());
				return sprite == null ? atlas.missing() : sprite;
			}

			@Override
			public TextureAtlasSprite reportMissingReference(String reference, ModelDebugName name) {
				return atlas.missing();
			}
		};
	}
}
