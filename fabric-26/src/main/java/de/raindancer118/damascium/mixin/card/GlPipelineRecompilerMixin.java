package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler;
import de.raindancer118.damascium.engine.SteadyOutputs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlPipelineRecompiler.class)
abstract class GlPipelineRecompilerMixin {
	@ModifyReturnValue(method = "decompileShader", at = @At("RETURN"))
	private String damascium$steady(String shader) {
		return SteadyOutputs.of(shader);
	}
}
