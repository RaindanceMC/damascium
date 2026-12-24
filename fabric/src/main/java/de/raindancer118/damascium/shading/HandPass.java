package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shaders.RenderStage;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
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
final class HandPass {
	/** How much of the depth is left for the hand. */
	private static final float DEPTH = 0.125F;
	private static final MultiBufferSource.BufferSource BUFFERS = buffers();
	/** Which half of the hand is being drawn, null for none. */
	private static Boolean solid;

	private HandPass() {}

	/** A glint is written side by side with what it lies on, so it needs a buffer of its own. */
	private static MultiBufferSource.BufferSource buffers() {
		var own = new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>();
		for (var type : List.of(Sheets.translucentCullBlockSheet(), Sheets.translucentItemSheet(), RenderType.armorEntityGlint(),
				RenderType.glint(), RenderType.glintTranslucent(), RenderType.entityGlint(), RenderType.entityGlintDirect())) {
			own.put(type, new ByteBufferBuilder(type.bufferSize()));
		}
		return MultiBufferSource.immediateWithBuffers(own, new ByteBufferBuilder(RenderType.TRANSIENT_BUFFER_SIZE));
	}

	private static boolean isTranslucent(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item
				&& ItemBlockRenderTypes.getChunkRenderType(item.getBlock().defaultBlockState()) == RenderType.translucent();
	}

	/** Whether an item has to wait for the other half. */
	static boolean skips(ItemStack stack) {
		return solid != null && solid == isTranslucent(stack);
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
		renderer.resetProjectionMatrix(
				new Matrix4f().scale(1, 1, DEPTH).mul(renderer.getProjectionMatrix(renderer.getFov(camera, partialTick, false))));
		var pose = new PoseStack();
		renderer.bobHurt(pose, partialTick);
		if (game.options.bobView().get()) {
			renderer.bobView(pose, partialTick);
		}
		var view = RenderSystem.getModelViewStack();
		view.pushMatrix().set(pose.last().pose());
		RenderSystem.applyModelViewMatrix();
		solid = solidPart;
		try {
			hands.renderHandsWithItems(partialTick, new PoseStack(), BUFFERS, game.player,
					game.getEntityRenderDispatcher().getPackedLightCoords(camera.getEntity(), partialTick));
			BUFFERS.endBatch();
		} finally {
			solid = null;
			view.popMatrix();
			RenderSystem.applyModelViewMatrix();
			renderer.resetProjectionMatrix(projection);
			VertexMarks.stage(RenderStage.NONE);
		}
	}

	private static boolean isVisible(Camera camera) {
		var game = Minecraft.getInstance();
		return game.gameRenderer.renderHand && !game.gameRenderer.isPanoramicMode() && !camera.isDetached()
				&& camera.getEntity() instanceof Player
				&& !((LivingEntity) camera.getEntity()).isSleeping() && !game.options.hideGui
				&& game.gameMode.getPlayerMode() != GameType.SPECTATOR;
	}
}
