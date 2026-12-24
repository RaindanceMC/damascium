package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Registry;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

/** Asks a server with Damascium for tiles, and again after a while. Such a server has seen more than the player. */
final class RemoteTiles {
	/** At a time, so that what is near later on does not have to wait for long. */
	private static final int MOST_ON_THEIR_WAY = 2 * TileMessage.Question.MOST;
	/** Until somebody looks whether a tile is still the same. */
	private static final long PATIENCE_NANOS = TimeUnit.MINUTES.toNanos(1);
	/** An answer that takes longer does not come any more. */
	private static final long LOST_NANOS = TimeUnit.SECONDS.toNanos(20);

	private final ClientPacketListener connection;
	private final ResourceLocation world;
	private final Registry<Biome> biomes;
	private final TileKeeper keeper;
	/** When somebody has asked for a tile last. */
	private final Long2LongOpenHashMap asked = new Long2LongOpenHashMap();
	/** What the server has said about each tile. Only for the thread of the keeper. */
	private final Long2IntOpenHashMap versions = new Long2IntOpenHashMap();
	private final AtomicInteger onTheirWay = new AtomicInteger();
	private long lastQuestion;
	/** Where to go on in the list of tiles. */
	private int next;

	RemoteTiles(ClientPacketListener connection, ClientLevel level, Registry<Biome> biomes, TileKeeper keeper) {
		this.connection = connection;
		world = level.dimension().location();
		this.biomes = biomes;
		this.keeper = keeper;
	}

	/** Whether the server says that it can answer. */
	static boolean arePossible(ClientPacketListener connection) {
		return connection != null && connection.serverBrand() != null && connection.serverBrand().contains(HorizonServer.NAME);
	}

	/** The tiles are other ones now. */
	void restart() {
		next = 0;
	}

	/** @param tiles all that matter, the most important ones first */
	void ask(LongArrayList tiles, long now) {
		if (now - lastQuestion > LOST_NANOS) {
			onTheirWay.set(0);
		}
		int most = Math.min(TileMessage.Question.MOST, MOST_ON_THEIR_WAY - onTheirWay.get());
		var question = new LongArrayList();
		for (int end = Math.min(tiles.size(), next + 8 * TileMessage.Question.MOST); next < end && question.size() < most; next++) {
			long tile = tiles.getLong(next);
			if (!asked.containsKey(tile) || now - asked.get(tile) > PATIENCE_NANOS) {
				asked.put(tile, now);
				question.add(tile);
			}
		}
		if (next >= tiles.size()) {
			next = 0;
		}
		if (!question.isEmpty()) {
			lastQuestion = now;
			onTheirWay.addAndGet(question.size());
			keeper.now(data -> send(data, question.toLongArray()));
		}
	}

	private void send(TileData data, long[] tiles) {
		var known = new int[tiles.length];
		for (int i = 0; i < tiles.length; i++) {
			long tile = tiles[i];
			if (!versions.containsKey(tile)) {
				var columns = data.get(tile);
				versions.put(tile, columns == null ? 0 : NamedTile.of(columns, biomes).version());
			}
			known[i] = versions.get(tile);
		}
		connection.getConnection().send(new ServerboundCustomPayloadPacket(new TileMessage.Question(world, tiles, known)));
	}

	/** To be called on any thread. */
	void take(TileMessage.Answer answer) {
		if (!answer.world().equals(world)) {
			return;
		}
		onTheirWay.decrementAndGet();
		if (answer.columns() != null) {
			keeper.now(data -> {
				versions.put(answer.tile(), answer.version());
				data.replace(answer.tile(), answer.columns().columns(biomes));
			});
		}
	}
}
