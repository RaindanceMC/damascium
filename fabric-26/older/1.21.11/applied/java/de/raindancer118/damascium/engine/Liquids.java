package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.resources.model.SpriteGetter;

/** Minecraft's builder for water and lava. */
final class Liquids {
	private Liquids() {}

	static LiquidBlockRenderer of(SpriteGetter textures) {
		return new LiquidBlockRenderer(material -> textures.get(material, () -> "liquid"));
	}
}
