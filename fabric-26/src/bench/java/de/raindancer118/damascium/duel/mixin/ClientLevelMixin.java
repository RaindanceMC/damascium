package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With -Dduel.still=true no leaf falls. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
	private void duel$rests(int x, int y, int z, CallbackInfo ci) {
		if (Duel.STILL) {
			ci.cancel();
		}
	}
}
