package de.raindancer118.damascium.mixin.batch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.batch.Batching;
import de.raindancer118.damascium.batch.StaticBlockEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws block entities from their recordings while nothing about them changes, see {@link StaticBlockEntities}. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@WrapOperation(
			method = "setupAndRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V"))
	private static void damascium$repeat(BlockEntityRenderer<BlockEntity> renderer, BlockEntity block, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, int overlay, Operation<Void> render) {
		if (!(buffers instanceof Batching batching) || !batching.damascium$collects() || block.getLevel() == null
				|| !StaticBlockEntities.draw(renderer, block, partialTick, pose, batching, light, overlay)) {
			render.call(renderer, block, partialTick, pose, buffers, light, overlay);
		}
	}

	@Inject(method = "onResourceManagerReload", at = @At("HEAD"))
	private void damascium$invalidateRecordings(ResourceManager resources, CallbackInfo ci) {
		StaticBlockEntities.invalidate();
	}
}
