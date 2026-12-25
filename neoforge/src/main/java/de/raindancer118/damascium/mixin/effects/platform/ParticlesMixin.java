package de.raindancer118.damascium.mixin.effects.platform;

import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.shading.Frame;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the living world behind the particles of the game, while their light is still on. NeoForge draws the solid half earlier. */
@Mixin(ParticleEngine.class)
abstract class ParticlesMixin {
	@Inject(
			method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V", remap = false))
	private void damascium$draw(LightTexture light, Camera camera, float partialTick, Frustum frustum,
			Predicate<ParticleRenderType> types, CallbackInfo ci) {
		Effects.draw(camera, partialTick, damascium$isTurn(types, ParticleRenderType.PARTICLE_SHEET_OPAQUE),
				damascium$isTurn(types, ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT));
	}

	private static boolean damascium$isTurn(Predicate<ParticleRenderType> types, ParticleRenderType type) {
		return types.test(type) && Frame.draws(type);
	}
}
