package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What one world looks like from far away, without its hidden places. */
public final class Land {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** Which places were hidden when the tiles in a folder were made. */
	private static final String MARK = "hidden";

	private final Identifier name;
	private final Registry<Biome> biomes;
	private final HiddenPlaces hidden;
	private final TileKeeper keeper;
	/** Of the tiles that somebody has asked for. Only for the thread of the keeper. */
	private final Long2IntOpenHashMap versions = new Long2IntOpenHashMap();
	private final LongAdder sentTiles = new LongAdder();
	private volatile boolean isWanted = true;

	/** @param previous the end of one that may still be busy with the same files, or null */
	Land(ServerLevel level, Path root, HiddenPlaces hidden, CountDownLatch previous) {
		this.hidden = hidden;
		name = level.dimension().identifier();
		biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
		var world = ChunkBlocks.World.of(level);
		var folder = StoredWorld.folder(root, name);
		var fixer = level.getServer().getFixerUpper();
		var store = new TileStore(folder, "horizon", level.dimension(), biomes, fixer);
		var files = level.getServer().storageSource.getDimensionPath(level.dimension()).resolve("region");
		var supply = new FreshSupply(
				() -> StoredWorld.of(files, StoredWorld.memory(folder), fixer, chunk -> ChunkBlocks.of(Starlight.asMinecraft(chunk), world)
						.filter(found -> !hidden.hasChunk(found.pos().x(), found.pos().z())).map(found -> new Supply.Found(found.pos(), found))),
				files, this::takeWish, System::nanoTime);
		int sea = Caves.sea(world.hasSky(), level.isFlat(), level.getMinY());
		keeper = new TileKeeper(store, supply, null, ChunkPos.containing(level.getRespawnData().pos()), new BlockShapes(), world.hasSky(),
				sea, versions::remove, prepare(folder, hidden.mark(), previous));
	}

	/** Tiles that were made while other places were hidden have to go before anybody reads them. */
	private static CountDownLatch prepare(Path folder, String mark, CountDownLatch previous) {
		var ready = new CountDownLatch(1);
		var thread = new Thread(() -> {
			try {
				if (previous != null) {
					previous.await();
				}
				if (!mark.equals(mark(folder))) {
					forget(folder);
					Files.createDirectories(folder);
					Files.writeString(folder.resolve(MARK), mark);
				}
				ready.countDown();
			} catch (IOException | UncheckedIOException failure) {
				LOG.error("No distant land for {}, or hidden places might be seen. Delete this folder", folder, failure);
			} catch (InterruptedException stopped) {
				Thread.currentThread().interrupt();
			}
		}, "Damascium horizon start");
		thread.setDaemon(true);
		thread.start();
		return ready;
	}

	private static String mark(Path folder) throws IOException {
		try {
			return Files.readString(folder.resolve(MARK));
		} catch (NoSuchFileException never) {
			return Files.exists(folder) ? null : "";
		}
	}

	/** Only what this has made itself. Dimensions with longer names have their folders in here too. */
	private static void forget(Path folder) throws IOException {
		Files.deleteIfExists(folder.resolve(MARK));
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			delete(folder.resolve(Integer.toString(level)));
		}
		delete(StoredWorld.memory(folder));
	}

	private static void delete(Path folder) throws IOException {
		if (Files.exists(folder)) {
			try (var all = Files.walk(folder)) {
				for (var file : (Iterable<Path>) all.sorted(Comparator.reverseOrder())::iterator) {
					Files.delete(file);
				}
			}
		}
	}

	private boolean takeWish() {
		boolean wasWanted = isWanted;
		isWanted = false;
		return wasWanted;
	}

	void playerAsks(ChunkPos player) {
		isWanted = true;
		keeper.playerMoved(player);
	}

	boolean hides(HiddenPlaces places) {
		return hidden.mark().equals(places.mark());
	}

	/** @param failed is told if there will be no answer */
	void answer(long tile, int known, Consumer<TileMessage.Answer> to, Runnable failed) {
		keeper.now(data -> {
			try {
				to.accept(answer(data, tile, known));
				sentTiles.increment();
			} catch (RuntimeException failure) {
				failed.run();
				throw failure;
			}
		}, tile);
	}

	private TileMessage.Answer answer(TileData data, long tile, int known) {
		if (known != 0 && versions.get(tile) == known) {
			return new TileMessage.Answer(name, tile, known, null);
		}
		var columns = Optional.ofNullable(data.get(tile));
		if (columns.isEmpty() && (known == 0 || !hidden.touches(tile))) {
			return new TileMessage.Answer(name, tile, 0, null);
		}
		// Who has seen a place before it was hidden, gets nothing in its place
		var named = NamedTile.of(columns.orElseGet(() -> Columns.unknown(TileKey.SIDE)), biomes);
		int version = named.version();
		versions.put(tile, version);
		return new TileMessage.Answer(name, tile, version, version == known ? null : named);
	}

	/** @return whether every chunk of the world is in here */
	public boolean isComplete() {
		return keeper.isResting();
	}

	public long sentTiles() {
		return sentTiles.sum();
	}

	/** @return opens once everything is stored */
	CountDownLatch close() {
		keeper.close();
		return keeper.end();
	}
}
