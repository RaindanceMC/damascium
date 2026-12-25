package de.raindancer118.damascium.looks;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Textures and models to try the shapes on. */
final class Sprites {
	private Sprites() {}

	/** Somewhere in the middle of an atlas. */
	static TextureAtlasSprite sprite(String name) {
		var contents = new SpriteContents(ResourceLocation.withDefaultNamespace(name), new FrameSize(16, 16), new NativeImage(16, 16, true),
				ResourceMetadata.EMPTY);
		return new TextureAtlasSprite(ResourceLocation.withDefaultNamespace("atlas"), contents, 64, 64, 16, 32) {};
	}

	/** Upright and looks to the south, at the back of the block. */
	static BakedQuad upright(TextureAtlasSprite sprite, float height) {
		var corners = new Vector3f[] {new Vector3f(0, height, 0), new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(1, height, 0)};
		return Cards.front(corners, Cards.Patch.all(sprite), Cards.WHITE, 0, Direction.SOUTH, false);
	}

	/** With one quad on each side. */
	static SimpleBakedModel cube(TextureAtlasSprite sprite) {
		var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		for (var side : Direction.values()) {
			sides.put(side, List.of(new BakedQuad(upright(sprite, 1).getVertices(), 0, side, sprite, true)));
		}
		return model(List.of(), sides, sprite);
	}

	static SimpleBakedModel loose(TextureAtlasSprite sprite, BakedQuad... quads) {
		var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
		for (var side : Direction.values()) {
			sides.put(side, new ArrayList<>());
		}
		return model(List.of(quads), sides, sprite);
	}

	private static SimpleBakedModel model(List<BakedQuad> free, EnumMap<Direction, List<BakedQuad>> sides, TextureAtlasSprite sprite) {
		return new SimpleBakedModel(free, sides, true, true, true, sprite, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
	}
}
