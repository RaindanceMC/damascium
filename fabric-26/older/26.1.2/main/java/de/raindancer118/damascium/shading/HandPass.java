package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shaders.RenderStage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.joml.Matrix4f;

/**
 * The hand of the player. With a pack it is part of the world: what is solid comes before the deferred programs, the rest at the very end.
 * It is pressed flat towards the camera, so that it does not vanish in walls.
 *
 * <p>When and how comes from Iris (HandRenderer, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
public final class HandPass {
	/** How much of the depth is left for the hand. */
	private static final float DEPTH = 0.125F;
	/** Which half of the hand is being drawn, null for none. */
	private static Boolean solid;

	private HandPass() {}

	private static boolean isTranslucent(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && GameModels.isTranslucent(item.getBlock().defaultBlockState());
	}

	/** Whether an item has to wait for the other half. */
	static boolean skips(ItemStack stack) {
		return solid != null && solid == isTranslucent(stack);
	}

	/** @return what draws the hand: Minecraft's own only if it asked for that */
	public static FeatureRenderDispatcher dispatcher(FeatureRenderDispatcher own) {
		return solid == null ? own : Features.dispatcher();
	}

	/** @param solidPart whether to draw what is solid, otherwise the rest */
	static void draw(boolean solidPart, float partialTick, Camera camera, Matrix4f projection) {
		var game = Minecraft.getInstance();
		var renderer = game.gameRenderer;
		var hands = renderer.itemInHandRenderer;
		boolean isMainTranslucent = isTranslucent(hands.mainHandItem);
		boolean isOffTranslucent = isTranslucent(hands.offHandItem);
		boolean isEmpty = solidPart ? isMainTranslucent && isOffTranslucent : !isMainTranslucent && !isOffTranslucent;
		if (isEmpty || !isVisible(camera)) {
			return;
		}
		VertexMarks.stage(solidPart ? RenderStage.HAND_SOLID : RenderStage.HAND_TRANSLUCENT);
		var bobbing = new PoseStack();
		renderer.bobHurt(Features.camera(), bobbing);
		if (game.options.bobView().get()) {
			renderer.bobView(Features.camera(), bobbing);
		}
		Features.setView(bobbing.last().pose(), new Matrix4f().scale(1, 1, DEPTH).mul(Features.projectionOfHand()),
				ProjectionType.PERSPECTIVE);
		solid = solidPart;
		try {
			hands.renderHandsWithItems(partialTick, new PoseStack(), Features.storage(), game.player,
					game.getEntityRenderDispatcher().getPackedLightCoords(camera.entity(), partialTick));
		} finally {
			solid = null;
			Features.forget();
			Features.restoreView();
			VertexMarks.stage(RenderStage.NONE);
		}
	}

	private static boolean isVisible(Camera camera) {
		var game = Minecraft.getInstance();
		return !Features.camera().isPanoramicMode && !camera.isDetached() && camera.entity() instanceof Player
				&& !((LivingEntity) camera.entity()).isSleeping() && !game.options.hideGui
				&& game.gameMode.getPlayerMode() != GameType.SPECTATOR;
	}
}
