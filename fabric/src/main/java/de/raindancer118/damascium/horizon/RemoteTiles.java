package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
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

	private final Consumer<TileMessage.Question> server;
	private final ResourceLocation world;
	private final Registry<Biome> biomes;
	private final TileKeeper keeper;
	/** When somebody has asked for a tile last. */
	private final Long2LongOpenHashMap asked = new Long2LongOpenHashMap();
	/** What goes into the next question. */
	private final LongArrayList question = new LongArrayList();
	/** Which version of each tile is here. Only for the thread of the keeper, and so is the next one. */
	private final Long2IntOpenHashMap versions = new Long2IntOpenHashMap();
	/** Tiles without an answer yet. */
	private final LongOpenHashSet awaited = new LongOpenHashSet();
	private final AtomicInteger onTheirWay = new AtomicInteger();
	private volatile boolean hasAnswered;
	private long lastQuestion;
	/** Where to go on in the list of tiles. */
	private int next;

	/**
	 * @param server gets the questions
	 * @param world the dimension
	 */
	RemoteTiles(Consumer<TileMessage.Question> server, ResourceLocation world, Registry<Biome> biomes, TileKeeper keeper) {
		this.server = server;
		this.world = world;
		this.biomes = biomes;
		this.keeper = keeper;
	}

	/** @return whether a server that calls itself that can answer */
	static boolean arePossible(String brand) {
		return brand != null && brand.contains(HorizonServer.NAME);
	}

	/** @return false as long as the server only has the name of one that knows far terrain */
	boolean hasAnswered() {
		return hasAnswered;
	}

	/** A tile is not what the server has sent any more. Only for the thread of the keeper. */
	void changed(long tile) {
		versions.remove(tile);
	}

	/** @param tiles all that matter, the most important ones first */
	void ask(LongArrayList tiles, long now) {
		if (now - lastQuestion > LOST_NANOS) {
			onTheirWay.set(0);
		}
		int most = Math.min(TileMessage.Question.MOST, MOST_ON_THEIR_WAY - onTheirWay.get());
		question.clear();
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
			var tilesOfQuestion = question.toLongArray();
			keeper.now(data -> send(data, tilesOfQuestion));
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
			awaited.add(tile);
		}
		server.accept(new TileMessage.Question(world, tiles, known));
	}

	/** To be called on any thread. */
	void take(TileMessage.Answer answer) {
		if (!answer.world().equals(world)) {
			return;
		}
		hasAnswered = true;
		onTheirWay.updateAndGet(count -> Math.max(0, count - 1));
		keeper.now(data -> {
			if (awaited.remove(answer.tile()) && answer.columns() != null) {
				data.replace(answer.tile(), answer.columns().columns(biomes));
				versions.put(answer.tile(), answer.version());
			}
		});
	}
}
