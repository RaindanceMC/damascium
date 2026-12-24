package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** What players hear about the view distance is what the worlds of the server give. */
class RadiusTest {
	private static Unsafe unsafe;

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
	static void start() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		unsafe = (Unsafe) field.get(null);
	}

	/** Names are different outside of development, so the type says which field it is. */
	private static void set(Class<?> type, Object object, Class<?> kind, Object value) {
		for (var field : type.getDeclaredFields()) {
			if (field.getType() == kind) {
				unsafe.putObject(object, unsafe.objectFieldOffset(field), value);
				return;
			}
		}
		throw new AssertionError(type + " has no " + kind);
	}

	private static ServerLevel level() throws ReflectiveOperationException {
		var map = (ChunkMap) unsafe.allocateInstance(ChunkMap.class);
		var manager = ChunkMap.DistanceManager.class.getDeclaredConstructor(ChunkMap.class, Executor.class, Executor.class);
		manager.setAccessible(true);
		Executor now = Runnable::run;
		set(ChunkMap.class, map, ChunkMap.DistanceManager.class, manager.newInstance(map, now, now));
		set(ChunkMap.class, map, PlayerMap.class, new PlayerMap());
		var chunks = (ServerChunkCache) unsafe.allocateInstance(ServerChunkCache.class);
		set(ServerChunkCache.class, chunks, ChunkMap.class, map);
		var level = (ServerLevel) unsafe.allocateInstance(ServerLevel.class);
		set(ServerLevel.class, level, ServerChunkCache.class, chunks);
		return level;
	}

	@Test
	void saysWhatTheServerGives() throws ReflectiveOperationException {
		var levels = new LinkedHashMap<Object, ServerLevel>();
		levels.put(Level.OVERWORLD, level());
		levels.put(Level.NETHER, level());
		var server = unsafe.allocateInstance(DedicatedServer.class);
		for (var field : MinecraftServer.class.getDeclaredFields()) {
			if (field.getGenericType().getTypeName().contains(ServerLevel.class.getName())) {
				unsafe.putObject(server, unsafe.objectFieldOffset(field), levels);
			}
		}
		var players = (Players) unsafe.allocateInstance(Players.class);
		players.told = new ArrayList<>();
		set(PlayerList.class, players, MinecraftServer.class, server);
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
