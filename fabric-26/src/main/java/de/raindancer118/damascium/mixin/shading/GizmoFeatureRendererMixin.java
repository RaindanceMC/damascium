package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.feature.GizmoFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that lines for debugging come next. */
@Mixin(GizmoFeatureRenderer.class)
abstract class GizmoFeatureRendererMixin {
	@Inject(method = "buildGroup", at = @At("HEAD"))
	private void damascium$debug(CallbackInfo ci) {
		Frame.noEntity();
		Frame.stage(RenderStage.DEBUG);
	}
}
