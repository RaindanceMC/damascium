package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Has far terrain for all players with Damascium on a server. Each world that somebody has asked for gets one, and from then on it follows
 * what happens there. Only for the thread of the server.
 */
public final class HorizonServer {
	/** What the server tells players about itself, behind its own name. */
	public static final String NAME = "Damascium";
	private static final Map<ServerLevel, HorizonServer> ALL = new HashMap<>();
	/** What Minecraft tells every player whose world is not flat. */
	private static final int HEIGHT_OF_HORIZON = 63;
	/** How many tiles each player waits for. */
	private static final Map<ServerPlayer, AtomicInteger> WAITING = new WeakHashMap<>();
	/** Our own players never ask for so many at once. */
	private static final int MOST_WAITING = 4 * TileMessage.Question.MOST;
	private static final long LAST_WAIT_MILLIS = TimeUnit.SECONDS.toMillis(30);

	private final Registry<Biome> biomes;
	private final ChunkBlocks.World world;
	private final TileKeeper keeper;
	/** Of the tiles that somebody has asked for. Only for the thread of the keeper. */
	private final Long2IntOpenHashMap versions = new Long2IntOpenHashMap();

	private HorizonServer(ServerLevel level) {
		biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
		world = ChunkBlocks.World.of(level);
		var folder = StoredWorld.folder(level);
		var store = new TileStore(folder, "horizon", level.dimension(), biomes, level.getServer().getFixerUpper());
		keeper = new TileKeeper(store, StoredWorld.of(level, folder, world), null, new ChunkPos(level.getSharedSpawnPos()),
				new BlockShapes(), world.hasSky(), sea(level), versions::remove, null);
	}

	/** The same number as their games come to. */
	private static int sea(ServerLevel level) {
		return level.isFlat() ? 0 : HEIGHT_OF_HORIZON - level.getMinBuildHeight();
	}

	/** Whether players may ask. Who plays in a world of their own has {@link Horizon}. */
	public static boolean isOn(MinecraftServer server) {
		return server.isDedicatedServer() && Settings.get().sendsHorizon;
	}

	/** @return null if nobody has ever asked for this world, or if there is no sky */
	private static HorizonServer of(ServerLevel level, boolean isWanted) {
		if (!isOn(level.getServer()) || level.dimensionType().hasCeiling()) {
			return null;
		}
		var known = ALL.get(level);
		if (known == null && (isWanted || !ALL.containsKey(level) && Files.exists(StoredWorld.folder(level)))) {
			known = new HorizonServer(level);
		}
		ALL.put(level, known);
		return known;
	}

	/** To be called on any thread. */
	public static void ask(ServerPlayer player, Connection connection, TileMessage.Question question) {
		player.server.execute(() -> {
			var horizon = question.world().equals(player.serverLevel().dimension().location()) ? of(player.serverLevel(), true) : null;
			if (horizon != null) {
				horizon.answer(player, connection, question);
			}
		});
	}

	private void answer(ServerPlayer player, Connection connection, TileMessage.Question question) {
		var waiting = WAITING.computeIfAbsent(player, somebody -> new AtomicInteger());
		keeper.playerMoved(player.chunkPosition());
		double farthest = 2.0 * Settings.FARTHEST_HORIZON * ChunkScan.SIDE;
		for (int i = 0; i < question.tiles().length && waiting.get() < MOST_WAITING; i++) {
			long tile = question.tiles()[i];
			int version = question.versions()[i];
			if (TileKey.level(tile) <= TileKey.HIGHEST_LEVEL && TileKey.distance(tile, player.getX(), player.getZ()) < farthest) {
				waiting.incrementAndGet();
				keeper.now(data -> send(connection, () -> answer(question.world(), data, tile, version), waiting));
			}
		}
	}

	/** A player who asks but never reads would fill up the memory, so an answer only counts as given once it is on its way. */
	private static void send(Connection connection, Supplier<TileMessage.Answer> answer, AtomicInteger waiting) {
		Runnable end = waiting::decrementAndGet;
		try {
			connection.send(new ClientboundCustomPayloadPacket(answer.get()), PacketSendListener.thenRun(end));
		} catch (RuntimeException failure) {
			end.run();
			throw failure;
		}
	}

	private TileMessage.Answer answer(ResourceLocation world, TileData data, long tile, int known) {
		if (known != 0 && versions.get(tile) == known) {
			return new TileMessage.Answer(world, tile, known, null);
		}
		var columns = data.get(tile);
		if (columns == null) {
			return new TileMessage.Answer(world, tile, 0, null);
		}
		var named = NamedTile.of(columns, biomes);
		int version = named.version();
		versions.put(tile, version);
		return new TileMessage.Answer(world, tile, version, version == known ? null : named);
	}

	/** A chunk has changed and goes to the disk. */
	public static void chunkSaved(ServerLevel level, LevelChunk chunk) {
		var horizon = of(level, false);
		if (horizon != null && chunk.isLightCorrect()) {
			horizon.keeper.scan(ChunkBlocks.of(chunk, level, horizon.world));
		}
	}

	/** Only returns when everything is on the disk. */
	public static void close(ServerLevel level) {
		var horizon = ALL.remove(level);
		if (horizon != null) {
			horizon.keeper.close();
			TileKeeper.await(horizon.keeper.end(), LAST_WAIT_MILLIS);
		}
	}
}
