package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.ClassList;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loads what a player will meet, in a world of their own and on servers alike, see {@link ClassList#fetchWhilePlaying}. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void damascium$fetchClasses(CallbackInfo ci) {
		ClassList.fetchWhilePlaying();
	}
}
