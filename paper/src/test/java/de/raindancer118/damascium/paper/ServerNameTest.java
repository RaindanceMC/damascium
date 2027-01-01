package de.raindancer118.damascium.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.papermc.paper.connection.PaperCommonConnection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.junit.jupiter.api.Test;

class ServerNameTest {
	@Test
	void minecraftCanWriteIt() {
		var packet = new ClientboundCustomPayloadPacket(new BrandPayload("Paper with Damascium"));
		var bytes = Unpooled.buffer();
		ConfigurationProtocols.CLIENTBOUND.codec().encode(bytes, packet);
		assertEquals(packet, ConfigurationProtocols.CLIENTBOUND.codec().decode(bytes));
	}

	@Test
	void paperStillHasTheField() throws ReflectiveOperationException {
		var type = PaperCommonConnection.class.getDeclaredField("packetListener").getType();
		assertTrue(ServerCommonPacketListenerImpl.class.isAssignableFrom(type));
	}
}
