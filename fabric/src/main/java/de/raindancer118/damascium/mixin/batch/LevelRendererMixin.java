package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.batch.Batching;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Collects everything that entities and block entities draw in a frame, see {@link Batching}. */
@Mixin(value = LevelRenderer.class, priority = 900)
abstract class LevelRendererMixin {
	@Shadow
	@Final
	private RenderBuffers renderBuffers;

	@Unique
	private Batching damascium$batching() {
		return (Batching) renderBuffers.bufferSource();
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=entities"))
	private void damascium$beginBatches(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		damascium$batching().damascium$begin();
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=destroyProgress"))
	private void damascium$endBatches(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		damascium$batching().damascium$end();
	}

	/** The last chance before Minecraft draws the types that come after all block entities. */
	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/RenderType;solid()Lnet/minecraft/client/renderer/RenderType;",
					ordinal = 1))
	private void damascium$afterBlockEntities(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer,
			LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		damascium$batching().damascium$end();
	}

	@Inject(method = "renderEntity", at = @At("HEAD"))
	private void damascium$next(Entity entity, double x, double y, double z, float partialTick, PoseStack pose, MultiBufferSource buffers,
			CallbackInfo ci) {
		damascium$batching().damascium$next();
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V"))
	private void damascium$nextBlock(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		damascium$batching().damascium$next();
	}
}
