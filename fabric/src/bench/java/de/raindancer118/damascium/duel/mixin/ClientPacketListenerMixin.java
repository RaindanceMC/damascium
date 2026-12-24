package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Parts;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only what is left of it on the render thread. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "updateLevelChunk", at = @At("HEAD"))
	private void duel$arrives(CallbackInfo ci) {
		Parts.ARRIVAL.begin();
	}

	@Inject(method = "updateLevelChunk", at = @At("RETURN"))
	private void duel$arrived(CallbackInfo ci) {
		Parts.ARRIVAL.end();
	}

	@Inject(method = {"applyLightData", "enableChunkLight"}, at = @At("HEAD"))
	private void duel$lights(CallbackInfo ci) {
		Parts.LIGHT.begin();
	}

	@Inject(method = {"applyLightData", "enableChunkLight"}, at = @At("RETURN"))
	private void duel$lit(CallbackInfo ci) {
		Parts.LIGHT.end();
	}
}
