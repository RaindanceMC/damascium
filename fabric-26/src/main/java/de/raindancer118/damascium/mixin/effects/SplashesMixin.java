package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.effects.Splashes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rain makes the splashes of {@link Splashes} instead of its own particles. */
@Mixin(ClientLevel.class)
abstract class SplashesMixin {
	@WrapWithCondition(
			method = "tickWeatherEffects",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$ownSplash(ClientLevel level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return !Splashes.rain(kind, x, y, z);
	}
}
