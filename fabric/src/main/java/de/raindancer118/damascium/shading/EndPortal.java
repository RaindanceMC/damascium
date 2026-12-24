package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Predicate;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.TheEndPortalRenderer;
import net.minecraft.core.Direction;

/**
 * The portal of the end for packs, which know nothing about Minecraft's own shader for it: a dark texture that wanders.
 *
 * <p>Looks like in Iris (MixinTheEndPortalRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
public final class EndPortal {
	/** How much of the texture is on a side. */
	private static final float SIZE = 0.2F;
	/** Textures per second. */
	private static final float SPEED = 0.01F;

	private EndPortal() {}

	/** @param down and up where the lower and the upper side are */
	public static void draw(PoseStack pose, MultiBufferSource buffers, Predicate<Direction> isVisible, float down, float up, int light,
			int overlay) {
		var buffer = buffers.getBuffer(RenderType.entitySolid(TheEndPortalRenderer.END_PORTAL_LOCATION));
		float offset = Frame.seconds() * SPEED % 1;
		for (var side : Direction.values()) {
			if (isVisible.test(side)) {
				side(pose.last(), buffer, side, corners(side, down, up), offset, light, overlay);
			}
		}
	}

	/** @return x, y and z of the four corners, one after another */
	private static float[] corners(Direction side, float down, float up) {
		return switch (side) {
			case UP -> new float[] {0, up, 1, 1, up, 1, 1, up, 0, 0, up, 0};
			case DOWN -> new float[] {0, down, 1, 0, down, 0, 1, down, 0, 1, down, 1};
			case NORTH -> new float[] {0, up, 0, 1, up, 0, 1, down, 0, 0, down, 0};
			case SOUTH -> new float[] {0, up, 1, 0, down, 1, 1, down, 1, 1, up, 1};
			case WEST -> new float[] {0, up, 1, 0, up, 0, 0, down, 0, 0, down, 1};
			case EAST -> new float[] {1, up, 1, 1, down, 1, 1, down, 0, 1, up, 0};
		};
	}

	private static void side(PoseStack.Pose pose, VertexConsumer buffer, Direction side, float[] corners, float offset, int light,
			int overlay) {
		for (int i = 0; i < 4; i++) {
			buffer.addVertex(pose, corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2]).setColor(0.075F, 0.15F, 0.2F, 1)
					.setUv(offset + (i > 1 ? SIZE : 0), offset + (i == 1 || i == 2 ? SIZE : 0)).setOverlay(overlay).setLight(light)
					.setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
		}
	}
}
