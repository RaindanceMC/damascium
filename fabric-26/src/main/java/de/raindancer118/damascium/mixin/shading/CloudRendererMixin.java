package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that clouds come next, or leaves them out because it paints its own. */
@Mixin(CloudRenderer.class)
abstract class CloudRendererMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$clouds(CallbackInfo ci) {
		Frame.stage(RenderStage.CLOUDS);
		if (Frame.hidesClouds()) {
			ci.cancel();
		}
	}
}
