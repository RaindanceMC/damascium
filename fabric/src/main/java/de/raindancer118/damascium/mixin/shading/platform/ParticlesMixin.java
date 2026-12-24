package de.raindancer118.damascium.mixin.shading.platform;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Skips the usual place of the particles if the pack has had all of them drawn before. */
@Mixin(LevelRenderer.class)
abstract class ParticlesMixin {
	@WrapWithCondition(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/particle/ParticleEngine;"
							+ "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F)V"))
	private boolean damascium$lateParticles(ParticleEngine engine, LightTexture light, Camera camera, float partialTick) {
		return Frame.lateParticles();
	}
}
