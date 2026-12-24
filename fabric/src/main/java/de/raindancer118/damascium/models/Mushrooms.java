package de.raindancer118.damascium.models;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What grows on a mooshroom, if a pack has a texture for it. Minecraft draws the block there. An empty texture means that the model of the
 * pack has mushrooms of its own.
 */
public final class Mushrooms {
	/** Where the two crossed planes begin in the block. */
	private static final float EDGE = 0.05f;

	private static final int VERTICES_PER_PLANE = 4;
	/** Minecraft's shaders leave out what has less alpha than that, 0 to 255. */
	private static final int LEAST_ALPHA = 26;

	/** null for the one of the block. */
	private static ResourceLocation red;
	private static ResourceLocation brown;
	private static boolean isRedEmpty;
	private static boolean isBrownEmpty;

	private Mushrooms() {}

	/** Looks for the textures of the packs. */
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
					if ((image.getPixelRGBA(x, y) >>> 24) >= LEAST_ALPHA) {
						return false;
					}
				}
			}
			return true;
		} catch (IOException unreadable) {
			return false;
		}
	}

	/** Whether the pack has a texture for this mushroom. */
	public static boolean isChanged(BlockState mushroom) {
		return mushroom.is(Blocks.RED_MUSHROOM) ? red != null : mushroom.is(Blocks.BROWN_MUSHROOM) && brown != null;
	}

	/** Draws two crossed planes like those of the block, as large as the block. */
	public static void draw(PoseStack pose, MultiBufferSource buffers, int light, boolean isOutline, BlockState mushroom, int overlay) {
		boolean isRed = mushroom.is(Blocks.RED_MUSHROOM);
		if (isRed ? isRedEmpty : isBrownEmpty) {
			return;
		}
		var texture = isRed ? red : brown;
		var to = buffers.getBuffer(isOutline ? RenderType.outline(texture) : RenderType.entityCutoutNoCull(texture));
		drawPlane(to, pose.last(), EDGE, 1 - EDGE, light, overlay);
		drawPlane(to, pose.last(), 1 - EDGE, EDGE, light, overlay);
	}

	/** @param fromZ where the plane begins, which goes from the left to the right in x */
	private static void drawPlane(VertexConsumer to, PoseStack.Pose pose, float fromZ, float toZ, int light, int overlay) {
		for (int corner = 0; corner < VERTICES_PER_PLANE; corner++) {
			boolean isRight = corner == 1 || corner == 2;
			boolean isUp = corner >= 2;
			to.addVertex(pose, isRight ? 1 - EDGE : EDGE, isUp ? 1 : 0, isRight ? toZ : fromZ).setColor(-1)
					.setUv(isRight ? 1 : 0, isUp ? 0 : 1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
		}
	}
}
