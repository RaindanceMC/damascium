package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.helpers.Rings;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells shader packs where rings begin to run over the water. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "doWaterSplashEffect", at = @At("HEAD"))
	private void damascium$fallsIn(CallbackInfo ci) {
		Rings.fallsIn((Entity) (Object) this);
	}
}
