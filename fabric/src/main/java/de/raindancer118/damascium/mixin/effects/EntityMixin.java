package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.effects.Splashes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever falls into water makes a crown of drops. The bubbles below the surface stay those of the game. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "doWaterSplashEffect", at = @At("HEAD"))
	private void damascium$fallsIn(CallbackInfo ci) {
		Splashes.fallsIn((Entity) (Object) this);
	}

	@WrapWithCondition(
			method = "doWaterSplashEffect",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$ownDrops(Level level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return kind != ParticleTypes.SPLASH || !Splashes.replaces((Entity) (Object) this);
	}
}
