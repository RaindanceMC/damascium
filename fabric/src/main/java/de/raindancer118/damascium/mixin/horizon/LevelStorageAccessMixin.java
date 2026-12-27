package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Far terrain of the world that was left just now may still be on its way into its folder. */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
abstract class LevelStorageAccessMixin {
	@Inject(method = "deleteLevel", at = @At("HEAD"))
	private void damascium$waitForLand(CallbackInfo ci) {
		Horizon.awaitLast();
	}
}
