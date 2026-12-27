package de.raindancer118.damascium.mixin.effects;

import de.raindancer118.damascium.effects.Effects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The living world goes on whenever the particles of the game do. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin implements Effects.Holder {
	@Shadow
	protected ClientLevel level;

	@Inject(method = "tick", at = @At("TAIL"))
	private void damascium$tick(CallbackInfo ci) {
		Effects.tick(level);
	}

	/** Another world, or new textures. */
	@Inject(method = "clearParticles", at = @At("TAIL"))
	private void damascium$forgetColors(CallbackInfo ci) {
		Effects.forgetColors();
	}

	@Inject(method = "setLevel", at = @At("TAIL"))
	private void damascium$clear(CallbackInfo ci) {
		Effects.clear();
	}
}
