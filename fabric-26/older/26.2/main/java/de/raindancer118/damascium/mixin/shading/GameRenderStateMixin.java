package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabulous graphics sort by drawing into five pictures, a pack does that on its own. */
@Mixin(GameRenderState.class)
abstract class GameRenderStateMixin {
	@Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
	private void damascium$onePicture(CallbackInfoReturnable<Boolean> result) {
		if (Shading.isOn()) {
			result.setReturnValue(false);
		}
	}
}
