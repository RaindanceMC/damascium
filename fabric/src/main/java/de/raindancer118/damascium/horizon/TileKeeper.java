package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.ThreadPriority;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.stream.IntStream;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Looks through chunks and keeps all tiles of a world up to date, on a thread of its own. */
final class TileKeeper {
	/** What a chunk looks like from far away. */
	private record Scanned(ChunkPos pos, Columns columns) {}

	/** So many threads look through chunks from the disk. The others are left to the game. */
	static final int THREADS = Math.max(1, Runtime.getRuntime().availableProcessors() / 4);
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final long SAVE_NANOS = TimeUnit.MINUTES.toNanos(1);
	/** So often coarse tiles follow while more and more chunks come. */
	private static final long SETTLE_NANOS = TimeUnit.SECONDS.toNanos(1);
	private static final long MEMORY = 24L << 20;
	private static final int TRIES = 50;
	private static final long RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

	private final LinkedBlockingDeque<Runnable> tasks = new LinkedBlockingDeque<>();
	private final TileStore store;
	/** Null for a world that is not on this computer. */
	private final WorldImport stored;
	/** Null if nobody makes new land. */
	private final Explorer explorer;
	private final ChunkBlocks.World world;
	private final TileData data;
	private final Thread thread;
	private volatile ChunkScan.Meaning meaning;
	private volatile ChunkPos player;
	private volatile boolean isClosing;
	/** Whether there was nothing left to do. */
	private volatile boolean isResting;

	/**
	 * @param stored chunks that are on the disk already, or null
	 * @param explorer makes new ones, or null
	 * @param player where the player is
	 * @param listener hears of every tile that is not the same any more, on another thread
	 * @param previous may still be busy with the same files, or null
	 */
	TileKeeper(TileStore store, WorldImport stored, Explorer explorer, ChunkPos player, ChunkScan.Meaning meaning, ChunkBlocks.World world,
			LongConsumer listener, TileKeeper previous) {
		this.store = store;
		this.stored = stored;
		this.explorer = explorer;
		this.player = player;
		this.meaning = meaning;
		this.world = world;
		data = new TileData(store, listener, MEMORY);
		thread = new Thread(() -> work(previous), "Damascium horizon");
		thread.setDaemon(true);
		thread.start();
	}

	void playerMoved(ChunkPos player) {
		this.player = player;
	}

	/** Blocks look different from now on. */
	void change(ChunkScan.Meaning meaning) {
		this.meaning = meaning;
	}

	void scan(ChunkBlocks chunk) {
		tasks.addLast(() -> put(scanned(chunk)));
	}

	/** Does something with the tiles before anything else that is left to do. */
	void now(Consumer<TileData> task) {
		tasks.addFirst(() -> task.accept(data));
	}

	private void put(Scanned chunk) {
		data.put(chunk.pos.x, chunk.pos.z, chunk.columns);
	}

	/** The world may change a chunk while somebody looks through it, and the textures may be on their way to be replaced. */
	private Scanned scanned(ChunkBlocks chunk) {
		for (int i = 1;; i++) {
			try {
				return new Scanned(chunk.pos(), new ChunkScan(meaning, world.hasSky()).scan(chunk));
			} catch (RuntimeException changedMeanwhile) {
				if (i == TRIES) {
					throw changedMeanwhile;
				}
				LockSupport.parkNanos(RETRY_NANOS);
			}
		}
	}

	private void takeStored() {
		var chunks = stored.next(player, pos -> data.isKnown(pos.x, pos.z));
		var parts = new ArrayList<CompletableFuture<List<Scanned>>>();
		for (int i = 0; i < THREADS; i++) {
			int first = i;
			parts.add(CompletableFuture.supplyAsync(() -> IntStream.iterate(first, chunk -> chunk < chunks.size(), chunk -> chunk + THREADS)
					.mapToObj(chunk -> scanStored(chunks.get(chunk))).flatMap(Optional::stream).toList(), Util.backgroundExecutor()));
		}
		parts.forEach(part -> part.join().forEach(this::put));
	}

	/** @return empty if the chunk is not finished or damaged */
	private Optional<Scanned> scanStored(CompoundTag tag) {
		Optional<ChunkBlocks> chunk;
		try {
			chunk = ChunkBlocks.of(tag, world);
		} catch (RuntimeException damaged) {
			LOG.warn("Far away, a chunk is left out because it cannot be read", damaged);
			return Optional.empty();
		}
		return chunk.map(this::scanned);
	}

	/** Whether every chunk is where it belongs. */
	boolean isResting() {
		return isResting && tasks.isEmpty();
	}

	boolean isClosing() {
		return isClosing;
	}

	/** Stores everything that is known by now, in the background. */
	void close() {
		isClosing = true;
		tasks.addLast(() -> {});
	}

	/** Waits until everything is stored, but not forever. */
	void join(long millis) {
		try {
			thread.join(millis);
		} catch (InterruptedException enough) {
			Thread.currentThread().interrupt();
		}
	}

	private void work(TileKeeper previous) {
		ThreadPriority.stepBack();
		if (previous != null) {
			previous.join(0);
		}
		long lastSaved = System.nanoTime();
		long lastSettled = lastSaved;
		while (true) {
			try {
				var task = nextTask();
				if (task != null) {
					task.run();
				} else if (isClosing) {
					data.save();
					store.close();
					return;
				}
				long now = System.nanoTime();
				if (now - lastSettled > SETTLE_NANOS) {
					data.settle();
					lastSettled = now;
				}
				if (now - lastSaved > SAVE_NANOS) {
					data.save();
					lastSaved = now;
				}
			} catch (InterruptedException stop) {
				isClosing = true;
			} catch (RuntimeException failure) {
				LOG.error("A part of the far terrain is missing", failure);
			}
		}
	}

	/** What somebody waits for goes first, then what is on the disk, then what nobody has seen. @return null if nothing came for a while */
	private Runnable nextTask() throws InterruptedException {
		var task = tasks.poll();
		if (task != null || isClosing) {
			return task;
		}
		if (stored != null && !stored.isDone()) {
			return this::takeStored;
		}
		if (explorer != null && explorer.advance(player, pos -> data.isKnown(pos.x, pos.z), this::scan)) {
			return tasks.poll(SETTLE_NANOS, TimeUnit.NANOSECONDS);
		}
		data.settle();
		isResting = true;
		task = tasks.poll(SAVE_NANOS, TimeUnit.NANOSECONDS);
		isResting = false;
		return task;
	}
}
