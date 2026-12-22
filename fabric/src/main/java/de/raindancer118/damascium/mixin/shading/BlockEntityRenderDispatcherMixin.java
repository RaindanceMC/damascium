package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which block entity it draws. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$enter(BlockEntity blockEntity, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
		Frame.blockEntity(blockEntity.getBlockState());
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$leave(BlockEntity blockEntity, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
		Frame.noEntity();
	}
}
