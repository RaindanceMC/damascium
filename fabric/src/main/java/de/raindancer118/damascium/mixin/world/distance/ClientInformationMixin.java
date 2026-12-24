package de.raindancer118.damascium.mixin.world.distance;

import de.raindancer118.damascium.Distance;
import net.minecraft.server.level.ClientInformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ClientInformation.class)
abstract class ClientInformationMixin {
	@ModifyArg(
			method = "write",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/network/FriendlyByteBuf;writeByte(I)Lnet/minecraft/network/FriendlyByteBuf;",
					ordinal = 0))
	private int damascium$fits(int distance) {
		return Distance.toSend(distance);
	}
}
