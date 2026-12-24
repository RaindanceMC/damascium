package de.raindancer118.damascium.mixin.world.distance;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.Distance;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Decodes view distances that do not fit into the signed byte of the packet, see {@link Distance}. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@ModifyExpressionValue(
			method = "updateOptions",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ClientInformation;viewDistance()I"))
	private int damascium$decodeDistance(int sent) {
		return Distance.received(sent);
	}
}
