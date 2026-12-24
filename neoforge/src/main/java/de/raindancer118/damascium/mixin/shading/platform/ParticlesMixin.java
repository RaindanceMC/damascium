package de.raindancer118.damascium.mixin.shading.platform;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.shading.Frame;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * NeoForge draws solid particles before the water and the others after it, packs expect all of them in Minecraft's place.
 * Of the three calls the first is for Fabulous graphics, the second for the solid ones and the third for the others.
 */
@Mixin(LevelRenderer.class)
abstract class ParticlesMixin {
	private static final String RENDER = "Lnet/minecraft/client/particle/ParticleEngine;render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F"
			+ "Lnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V";

	@WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER, ordinal = 1))
	private boolean damascium$solidParticles(ParticleEngine engine, LightTexture light, Camera camera, float partialTick, Frustum frustum,
			Predicate<ParticleRenderType> types) {
		return Frame.lateParticles() && !Frame.isDrawing();
	}

	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER, ordinal = 2), index = 4)
	private Predicate<ParticleRenderType> damascium$allParticles(Predicate<ParticleRenderType> types) {
		return Frame.isDrawing() ? type -> true : types;
	}

	@WrapWithCondition(
			method = "renderLevel",
			at = {@At(value = "INVOKE", target = RENDER, ordinal = 0), @At(value = "INVOKE", target = RENDER, ordinal = 2)})
	private boolean damascium$lateParticles(ParticleEngine engine, LightTexture light, Camera camera, float partialTick, Frustum frustum,
			Predicate<ParticleRenderType> types) {
		return Frame.lateParticles();
	}
}
