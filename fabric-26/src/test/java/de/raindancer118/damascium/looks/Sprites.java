package de.raindancer118.damascium.looks;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

/** Textures and models to try the shapes on. */
final class Sprites {
	private Sprites() {}

	/** Somewhere in the middle of an atlas. */
	static TextureAtlasSprite sprite(String name) {
		var contents = new SpriteContents(Identifier.withDefaultNamespace(name), new FrameSize(16, 16), new NativeImage(16, 16, true));
		return new TextureAtlasSprite(Identifier.withDefaultNamespace("atlas"), contents, 64, 64, 16, 32, 0) {};
	}

	/** Upright and looks to the south, at the back of the block. */
	static BakedQuad upright(TextureAtlasSprite sprite, float height) {
		return upright(sprite, height, Direction.SOUTH, false);
	}

	private static BakedQuad upright(TextureAtlasSprite sprite, float height, Direction light, boolean isShaded) {
		var corners = new Vector3f[] {new Vector3f(0, height, 0), new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(1, height, 0)};
		return Cards.front(corners, Cards.Patch.all(sprite), 0, light, isShaded);
	}

	/** With one quad on each side. */
	static BlockStateModel cube(TextureAtlasSprite sprite) {
		var quads = new Dress.Quads();
		for (var side : Direction.values()) {
			quads.at(side).add(upright(sprite, 1, side, true));
		}
		return model(quads, sprite);
	}

	static BlockStateModel loose(TextureAtlasSprite sprite, BakedQuad... free) {
		var quads = new Dress.Quads();
		quads.at(null).addAll(Arrays.asList(free));
		return model(quads, sprite);
	}

	private static BlockStateModel model(Dress.Quads quads, TextureAtlasSprite sprite) {
		return new SingleVariant(new SimpleModelWrapper(quads.collect(), true, new Material.Baked(sprite, false)));
	}
}
