package de.raindancer118.damascium.horizon;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataCache;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;

/**
 * Takes over what Distant Horizons has stored of a server, so that nobody has to walk everywhere again without it. In a world of one's own
 * {@link WorldImport} finds all of that. Asks nothing but what Distant Horizons offers to other mods.
 */
public final class Takeover implements Supply {
	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;
	/** So many are read at a time. */
	private static final int STEP = 64;
	private static final int FARTHEST = 4096 / CHUNKS;
	/** After so many rings of tiles in which there was nothing, nothing comes any more. */
	private static final int MOST_EMPTY = 24;

	private static Takeover current;
	private static TileKeeper keeper;
	/** The last keeper may still store something until then. */
	private static CountDownLatch lastEnd;

	private final IDhApiLevelWrapper level;
	private final BorrowedChunk.World world;
	private final Rings rings;
	private final AtomicInteger found = new AtomicInteger();
	/** The last ring in which there was anything. */
	private volatile int lastRing;
	private volatile boolean isDone;

	Takeover(IDhApiLevelWrapper level, BorrowedChunk.World world, ChunkPos player) {
		this.level = level;
		this.world = world;
		rings = new Rings(Math.floorDiv(player.x, CHUNKS), Math.floorDiv(player.z, CHUNKS), FARTHEST);
	}

	/** Whether Distant Horizons may know something that nobody else does. */
	public static boolean isPossible() {
		var game = Minecraft.getInstance();
		return game.level != null && game.getSingleplayerServer() == null && !game.level.dimensionType().hasCeiling();
	}

	public static boolean isRunning() {
		return current != null && !current.isDone;
	}

	/** @return how many chunks there are so far, or -1 if nobody has asked for them */
	public static int count() {
		return current == null ? -1 : current.found.get();
	}

	public static void start() {
		stop();
		var game = Minecraft.getInstance();
		var theirs = theirs(game.level);
		if (theirs == null) {
			return;
		}
		var biomes = game.level.registryAccess().registryOrThrow(Registries.BIOME);
		var player = game.player.chunkPosition();
		current = new Takeover(theirs, new BorrowedChunk.World(biomes, game.level.getMinBuildHeight(), game.level.getHeight()), player);
		var store = new TileStore(Horizon.folder(game.level), "horizon", game.level.dimension(), biomes, game.getFixerUpper());
		keeper = new TileKeeper(store, current, null, player, Horizon.substances(game.level), game.level.dimensionType().hasSkyLight(),
				Horizon.sea(game.level), tile -> {}, lastEnd);
		lastEnd = keeper.end();
	}

	private static IDhApiLevelWrapper theirs(ClientLevel level) {
		if (DhApi.Delayed.worldProxy == null || !DhApi.Delayed.worldProxy.worldLoaded()) {
			return null;
		}
		for (var wrapper : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) {
			if (wrapper.getWrappedMcObject() == level) {
				return wrapper;
			}
		}
		return null;
	}

	/** Keeps what is there by now. */
	public static void stop() {
		if (current != null) {
			current.isDone = true;
			current = null;
			keeper.close();
			keeper = null;
		}
	}

	/** Waits until everything is stored, but not forever. */
	static void finish(long millis) {
		stop();
		if (lastEnd != null) {
			TileKeeper.await(lastEnd, millis);
		}
	}

	@Override
	public boolean isDone() {
		return isDone;
	}

	@Override
	public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
		var chunks = new ArrayList<Chunk>();
		while (chunks.size() < STEP && !isDone) {
			int ring = rings.ring();
			long tile = rings.next();
			if (tile == Rings.END || ring - lastRing > MOST_EMPTY) {
				isDone = true;
				break;
			}
			// Theirs are as large as our tiles, so each has to be loaded only once. Without a cache they refuse
			var cache = DhApi.Delayed.terrainRepo.createSoftCache();
			for (int i = 0; i < CHUNKS * CHUNKS; i++) {
				var pos = new ChunkPos(TileKey.x(tile) * CHUNKS + i % CHUNKS, TileKey.z(tile) * CHUNKS + i / CHUNKS);
				if (isKnown.test(pos)) {
					lastRing = ring;
				} else {
					chunks.add(scanner -> read(pos, ring, cache).map(scanner));
				}
			}
		}
		return chunks;
	}

	private Optional<Found> read(ChunkPos pos, int ring, IDhApiTerrainDataCache cache) {
		var chunk = DhApi.Delayed.terrainRepo.getAllTerrainDataAtChunkPos(level, pos.x, pos.z, cache);
		if (!chunk.success || chunk.payload == null) {
			return Optional.empty();
		}
		return BorrowedChunk.of(chunk.payload, world).map(blocks -> {
			found.incrementAndGet();
			lastRing = Math.max(lastRing, ring);
			return new Found(pos, blocks);
		});
	}
}
