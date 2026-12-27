package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;

/** Where the models get theirs from. There are only the ones for blocks. */
final class Textures {
	private Textures() {}

	static MaterialBaker materials(SpriteLoader.Preparations atlas) {
		return new MaterialBaker() {
			@Override
			public Material.Baked get(Material material, ModelDebugName name) {
				var sprite = atlas.getSprite(material.sprite());
				return new Material.Baked(sprite == null ? atlas.missing() : sprite, sprite != null && material.forceTranslucent());
			}

			@Override
			public Material.Baked reportMissingReference(String reference, ModelDebugName name) {
				return new Material.Baked(atlas.missing(), false);
			}
		};
	}
}
