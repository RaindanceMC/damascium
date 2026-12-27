package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that rain and snow come next, and how it wants them. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	// NeoForge may have two methods of this name
	@Inject(method = "render*", at = @At("HEAD"))
	private void damascium$weather(CallbackInfo ci) {
		Frame.stage(RenderStage.RAIN_SNOW);
	}

	@ModifyExpressionValue(
			method = "render*",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/GameRenderState;useShaderTransparency()Z"))
	private boolean damascium$rainDepth(boolean isWritten) {
		return isWritten || Frame.hasDeepRain();
	}
}
