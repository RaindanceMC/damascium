package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.GameAround;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Shadow
	private ClientLevel level;

	@Inject(method = "handleSetSpawn", at = @At("RETURN"))
	private void damascium$knowTheWorld(CallbackInfo ci) {
		GameAround.hasSpawn(level);
	}
}
