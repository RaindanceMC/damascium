package de.raindancer118.damascium.models;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What grows on a mooshroom, if a pack has a texture for it. */
public final class Mushrooms {
	/** Where the two crossed planes begin in the block */
	private static final float EDGE = 0.05f;

	/** null for the one of the block */
	private static ResourceLocation red;
	private static ResourceLocation brown;
	private static boolean isRedEmpty;
	private static boolean isBrownEmpty;

	private Mushrooms() {}

	static void load(ResourceManager resources) {
		red = find("red", resources);
		brown = find("brown", resources);
		isRedEmpty = red != null && isEmpty(red, resources);
		isBrownEmpty = brown != null && isEmpty(brown, resources);
	}

	static void forget() {
		red = brown = null;
	}

	private static ResourceLocation find(String color, ResourceManager resources) {
		var texture = ResourceLocation.withDefaultNamespace("textures/entity/cow/" + color + "_mushroom.png");
		return resources.getResource(texture).isPresent() ? texture : null;
	}

	private static boolean isEmpty(ResourceLocation texture, ResourceManager resources) {
		try (var stream = resources.open(texture); var image = NativeImage.read(stream)) {
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					// What is below this is not drawn anyway
					if ((image.getPixelRGBA(x, y) >>> 24) >= 26) {
						return false;
					}
				}
			}
			return true;
		} catch (IOException unreadable) {
			return false;
		}
	}

	public static boolean isChanged(BlockState mushroom) {
		return mushroom.is(Blocks.RED_MUSHROOM) ? red != null : mushroom.is(Blocks.BROWN_MUSHROOM) && brown != null;
	}

	public static void draw(PoseStack pose, MultiBufferSource buffers, int light, boolean isOutline, BlockState mushroom, int overlay) {
		boolean isRed = mushroom.is(Blocks.RED_MUSHROOM);
		if (isRed ? isRedEmpty : isBrownEmpty) {
			return;
		}
		var texture = isRed ? red : brown;
		var to = buffers.getBuffer(isOutline ? RenderType.outline(texture) : RenderType.entityCutoutNoCull(texture));
		var place = pose.last();
		for (int plane = 0; plane < 2; plane++) {
			float near = plane == 0 ? EDGE : 1 - EDGE;
			for (int corner = 0; corner < 4; corner++) {
				boolean isFar = corner == 1 || corner == 2;
				boolean isUp = corner >= 2;
				to.addVertex(place, isFar ? 1 - EDGE : EDGE, isUp ? 1 : 0, isFar ? 1 - near : near).setColor(-1)
						.setUv(isFar ? 1 : 0, isUp ? 0 : 1).setOverlay(overlay).setLight(light).setNormal(place, 0, 1, 0);
			}
		}
	}
}
