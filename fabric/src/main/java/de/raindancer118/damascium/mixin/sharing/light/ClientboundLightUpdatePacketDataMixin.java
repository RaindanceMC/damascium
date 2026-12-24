package de.raindancer118.damascium.mixin.sharing.light;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.sharing.SharedLight;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the packet with light share the bytes of the server, which Minecraft copies twice. */
@Mixin(ClientboundLightUpdatePacketData.class)
abstract class ClientboundLightUpdatePacketDataMixin {
	@WrapOperation(
			method = "prepareSectionData",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/DataLayer;copy()Lnet/minecraft/world/level/chunk/DataLayer;"))
	private DataLayer damascium$skipCopy(DataLayer layer, Operation<DataLayer> original) {
		return layer;
	}

	@WrapOperation(
			method = "prepareSectionData",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/DataLayer;getData()[B"))
	private byte[] damascium$share(DataLayer layer, Operation<byte[]> original) {
		return SharedLight.read(layer);
	}
}
