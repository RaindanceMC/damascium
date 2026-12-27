package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Bare;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What players hear about the view distance is what the worlds of the server give. */
@SuppressWarnings("removal")
class RadiusTest {
	/** Writes down what it should send. */
	private static final class Players extends DedicatedPlayerList {
		List<Integer> told;

		private Players() {
			super(null, null, null);
		}

		@Override
		public void broadcastAll(Packet<?> packet) {
			told.add(((ClientboundSetChunkCacheRadiusPacket) packet).getRadius());
		}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static ServerLevel level() throws ReflectiveOperationException {
		var map = Bare.make(ChunkMap.class);
		var manager = ChunkMap.DistanceManager.class.getDeclaredConstructor(ChunkMap.class, TicketStorage.class, Executor.class,
				Executor.class);
		manager.setAccessible(true);
		Executor now = Runnable::run;
		Bare.put(map, ChunkMap.class, ChunkMap.DistanceManager.class, manager.newInstance(map, new TicketStorage(), now, now));
		Bare.put(map, ChunkMap.class, PlayerMap.class, new PlayerMap());
		var chunks = Bare.make(ServerChunkCache.class);
		Bare.put(chunks, ServerChunkCache.class, ChunkMap.class, map);
		var level = Bare.make(ServerLevel.class);
		Bare.put(level, ServerLevel.class, ServerChunkCache.class, chunks);
		return level;
	}

	@Test
	void saysWhatTheServerGives() throws ReflectiveOperationException {
		var levels = new LinkedHashMap<Object, ServerLevel>();
		levels.put(Level.OVERWORLD, level());
		levels.put(Level.NETHER, level());
		var server = Bare.make(DedicatedServer.class);
		for (var field : MinecraftServer.class.getDeclaredFields()) {
			if (field.getGenericType().getTypeName().contains(ServerLevel.class.getName())) {
				Bare.UNSAFE.putObject(server, Bare.UNSAFE.objectFieldOffset(field), levels);
			}
		}
		var players = Bare.make(Players.class);
		players.told = new ArrayList<>();
		Bare.put(players, PlayerList.class, MinecraftServer.class, server);
		var expected = new ArrayList<Integer>();
		for (int distance : new int[] {10, 32, 33, 64, 128, 300, 12, 1000, 2}) {
			players.setViewDistance(distance);
			expected.add(Math.min(distance, 128));
			assertEquals(expected, players.told);
			for (var level : levels.values()) {
				assertEquals(Math.min(distance, 128), level.getChunkSource().chunkMap.serverViewDistance);
			}
		}
	}
}
