package de.raindancer118.damascium.mixin.models;

import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the pack go on right after Minecraft has moved a model to draw it. All models of mobs, their clothes and blocks come by here. */
@Mixin(ModelFeatureRenderer.class)
abstract class ModelFeatureRendererMixin {
	@Inject(
			method = "prepareModel",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
	private void damascium$move(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
		if (PackModels.active) {
			PackModels.move(submit.model(), submit.state());
		}
	}

	@Inject(method = "prepareModel", at = @At("TAIL"))
	private void damascium$finish(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
		if (PackModels.active) {
			PackModels.finish(submit.model());
		}
	}
}
