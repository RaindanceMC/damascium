package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.Readouts;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Readouts} what was picked up, before it is taken away from the thing on the ground. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
	private void damascium$pickedUp(ClientboundTakeItemEntityPacket packet, CallbackInfo ci, @Local LivingEntity who,
			@Local ItemStack stack) {
		Readouts.pickedUp(who, stack, packet.getAmount());
	}
}
