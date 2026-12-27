package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Bare;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Land of a server has to be found again, whenever its world is opened. */
class ServerFolderTest {
	@BeforeAll
	static void load() {
		AllBiomes.load(false);
	}

	private static ClientLevel world(ServerData server) {
		var connection = Bare.make(ClientPacketListener.class);
		Bare.put(connection, ClientCommonPacketListenerImpl.class, ServerData.class, server);
		var level = Bare.make(ClientLevel.class);
		Bare.put(level, ClientLevel.class, ClientPacketListener.class, connection);
		return level;
	}

	/** Minecraft only says where it is once there is a player, and that is after the first world has opened. */
	@Test
	void knowsTheAddressBeforeThereIsAPlayer() {
		var server = new ServerData("Any", "play.example.org:25566", ServerData.Type.OTHER);

		assertEquals("play.example.org_25566", Horizon.address(world(server)));
	}

	@Test
	void hasANameWithoutAnAddress() {
		assertEquals("server", Horizon.address(world(null)));
	}
}
