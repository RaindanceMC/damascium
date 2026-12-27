package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;

/** Where the models get theirs from. There are only the ones for blocks. */
final class Textures {
	private Textures() {}

	static MaterialBaker materials(SpriteLoader.Preparations atlas) {
		return new MaterialBaker(atlas.missing()) {
			@Override
			protected Material.Baked bake(Material material) {
				return bakeForAtlas(material, atlas);
			}
		};
	}
}
