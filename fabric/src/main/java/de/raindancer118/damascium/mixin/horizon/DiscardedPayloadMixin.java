package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.TileMessage;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft skips messages that it does not know. Ours are among them. */
@Mixin(DiscardedPayload.class)
abstract class DiscardedPayloadMixin {
	@Inject(method = "codec", at = @At("HEAD"), cancellable = true)
	private static void damascium$knowOurs(ResourceLocation id, int most, CallbackInfoReturnable<StreamCodec<?, ?>> result) {
		var ours = TileMessage.codec(id);
		if (ours != null) {
			result.setReturnValue(ours);
		}
	}
}
