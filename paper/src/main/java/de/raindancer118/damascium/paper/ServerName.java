package de.raindancer118.damascium.paper;

import io.papermc.paper.connection.PaperCommonConnection;
import io.papermc.paper.connection.PlayerConnection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;

/**
 * What the server calls itself on the debug screen of a player. A message of a plugin on that channel would throw the player out, because
 * Minecraft only knows how to write its own kind there.
 */
final class ServerName {
	private ServerName() {}

	static void send(ServerCommonPacketListenerImpl to, String name) {
		to.send(new ClientboundCustomPayloadPacket(new BrandPayload(name)));
	}

	/** Before there is a player, Paper keeps it to itself. */
	static ServerCommonPacketListenerImpl listener(PlayerConnection connection) throws ReflectiveOperationException {
		var field = PaperCommonConnection.class.getDeclaredField("packetListener");
		field.setAccessible(true);
		return (ServerCommonPacketListenerImpl) field.get(connection);
	}
}
