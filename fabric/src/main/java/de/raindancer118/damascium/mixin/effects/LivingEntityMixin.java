package de.raindancer118.damascium.mixin.effects;

import de.raindancer118.damascium.effects.Pieces;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dead mobs fall apart instead of ending in white clouds. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Inject(method = "makePoofParticles", at = @At("HEAD"), cancellable = true)
	private void damascium$fallApart(CallbackInfo ci) {
		if (Pieces.fallApart((LivingEntity) (Object) this)) {
			ci.cancel();
		}
	}
}
