package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Those of breaking and broken blocks are in {@link ClientLevelMixin}. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	/** All of them come through here, those of other mods as well. */
	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void damascium$none(Particle particle, CallbackInfo ci) {
		if (!Settings.get().anyParticles) {
			ci.cancel();
		}
	}

	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void damascium$hidden(ParticleOptions options, double x, double y, double z, double speedX, double speedY, double speedZ,
			CallbackInfoReturnable<Particle> cir) {
		if (Details.hasHiddenParticles()) {
			var kind = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
			if (kind != null && Details.isHidden(kind.toString())) {
				cir.setReturnValue(null);
			}
		}
	}
}
