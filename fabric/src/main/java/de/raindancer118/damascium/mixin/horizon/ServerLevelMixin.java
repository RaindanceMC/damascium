package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.HorizonServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	/** All chunks are saved by now. */
	@Inject(method = "close", at = @At("HEAD"))
	private void damascium$closeHorizon(CallbackInfo ci) {
		HorizonServer.close((ServerLevel) (Object) this);
	}
}
