package de.raindancer118.damascium.mixin.horizon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.horizon.HorizonServer;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Players with Damascium read from the name of the server what they may ask it for. */
@Mixin(ServerConfigurationPacketListenerImpl.class)
abstract class ServerConfigurationPacketListenerImplMixin extends ServerCommonPacketListenerImpl {
	private ServerConfigurationPacketListenerImplMixin(MinecraftServer server, Connection connection, CommonListenerCookie cookie) {
		super(server, connection, cookie);
	}

	// NeoForge tells it one method later, once it knows what the player's game can do.
	@ModifyExpressionValue(
			method = {"startConfiguration", "runConfiguration"},
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getServerModName()Ljava/lang/String;"))
	private String damascium$addName(String name) {
		return HorizonServer.isOn(server) ? name + " with " + HorizonServer.NAME : name;
	}
}
