package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the particle engine draw only a part of its particles, because a pack may want the solid ones earlier. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	// With an asterisk, because NeoForge has two methods of that name
	@ModifyExpressionValue(
			method = "render*",
			at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
	private Object damascium$onePart(Object particles, @Local ParticleRenderType type) {
		return Frame.draws(type) ? particles : null;
	}
}
