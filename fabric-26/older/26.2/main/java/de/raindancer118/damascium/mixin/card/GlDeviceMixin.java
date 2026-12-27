package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.opengl.GlDevice;
import de.raindancer118.damascium.engine.SteadyOutputs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlDevice.class)
abstract class GlDeviceMixin {
	@ModifyExpressionValue(
			method = "compileShader",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/preprocessor/GlslPreprocessor;injectDefines(Ljava/lang/String;Lnet/minecraft/client/renderer/ShaderDefines;)Ljava/lang/String;"))
	private String damascium$steady(String shader) {
		return SteadyOutputs.of(shader);
	}
}
