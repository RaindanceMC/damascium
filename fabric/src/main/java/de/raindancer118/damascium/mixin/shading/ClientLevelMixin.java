package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Packs darken the sides of blocks themselves. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "getShade", at = @At("HEAD"), cancellable = true)
	private void damascium$bright(Direction side, boolean shaded, CallbackInfoReturnable<Float> result) {
		if (Frame.shadesItself()) {
			result.setReturnValue(1F);
		}
	}
}
