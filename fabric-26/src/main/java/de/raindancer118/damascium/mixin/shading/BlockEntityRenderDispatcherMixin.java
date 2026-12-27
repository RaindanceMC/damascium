package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which block entity it draws. */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@Inject(method = "submit", at = @At("HEAD"))
	private void damascium$enter(BlockEntityRenderState state, PoseStack pose, SubmitNodeCollector to, CameraRenderState camera,
			CallbackInfo ci) {
		Frame.blockEntity(state.blockState);
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void damascium$leave(BlockEntityRenderState state, PoseStack pose, SubmitNodeCollector to, CameraRenderState camera,
			CallbackInfo ci) {
		Frame.noEntity();
	}
}
