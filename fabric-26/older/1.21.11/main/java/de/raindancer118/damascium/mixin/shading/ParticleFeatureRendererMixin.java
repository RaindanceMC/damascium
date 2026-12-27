package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderPass;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.EarlyParticles;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ParticleFeatureRenderer;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws particles when the shader pack wants them, see {@link Frame#drawsParticles}. */
@Mixin(ParticleFeatureRenderer.class)
abstract class ParticleFeatureRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci) {
		if (Frame.isDrawing()) {
			Frame.noEntity();
			Frame.stage(RenderStage.PARTICLES);
		}
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$end(CallbackInfo ci) {
		if (Frame.isDrawing()) {
			Frame.stage(RenderStage.NONE);
		}
	}

	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector$ParticleGroupRenderer;render(Lnet/minecraft/client/renderer/state/QuadParticleRenderState$PreparedBuffers;Lnet/minecraft/client/renderer/feature/ParticleFeatureRenderer$ParticleBufferCache;Lcom/mojang/blaze3d/systems/RenderPass;Lnet/minecraft/client/renderer/texture/TextureManager;Z)V"))
	private boolean damascium$inTime(SubmitNodeCollector.ParticleGroupRenderer group, QuadParticleRenderState.PreparedBuffers prepared,
			ParticleFeatureRenderer.ParticleBufferCache cache, RenderPass pass, TextureManager textures, boolean isTranslucent) {
		return !Frame.isDrawing() || Frame.drawsParticles(isTranslucent, !EarlyParticles.areDrawn);
	}
}
