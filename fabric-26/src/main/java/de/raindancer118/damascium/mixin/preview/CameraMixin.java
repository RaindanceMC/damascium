package de.raindancer118.damascium.mixin.preview;

import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The middle of the picture belongs into the middle of the window next to the settings, that of the world as well. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void damascium$center(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) CameraRenderState state) {
		Preview.center(state.projectionMatrix);
	}
}
