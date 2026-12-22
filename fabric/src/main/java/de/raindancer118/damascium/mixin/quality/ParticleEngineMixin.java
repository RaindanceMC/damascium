package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	/** All of them come through here, those of other mods as well. */
	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void damascium$none(Particle particle, CallbackInfo ci) {
		if (!Settings.get().anyParticles) {
			ci.cancel();
		}
	}
}
