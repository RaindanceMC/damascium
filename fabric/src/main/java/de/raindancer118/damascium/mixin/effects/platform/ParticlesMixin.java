package de.raindancer118.damascium.mixin.effects.platform;

import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the living world behind the particles of the game, while their light is still on. */
@Mixin(ParticleEngine.class)
abstract class ParticlesMixin {
	@Inject(
			method = "render",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V", remap = false))
	private void damascium$draw(LightTexture light, Camera camera, float partialTick, CallbackInfo ci) {
		Effects.draw(camera, partialTick, Frame.draws(ParticleRenderType.PARTICLE_SHEET_OPAQUE),
				Frame.draws(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT));
	}
}
