package de.raindancer118.damascium.engine;

import java.util.Map;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.model.sprite.MaterialBaker;

/** Where the models get theirs from. There are only the ones for blocks. */
final class Textures {
	private Textures() {}

	static MaterialBaker materials(SpriteLoader.Preparations atlas) {
		return new MaterialBaker(atlas, new SpriteLoader.Preparations(0, 0, 0, atlas.missing(), Map.of(), atlas.readyForUpload()));
	}
}
