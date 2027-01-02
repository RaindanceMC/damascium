package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.ThreadPriority;
import de.raindancer118.damascium.horizon.TileData.Scanned;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Looks through chunks and keeps all tiles of a world up to date, on a thread of its own. */
final class TileKeeper {
	/** So many threads look through chunks from the disk. The others are left to the game. */
	static final int THREADS = Math.max(1, Runtime.getRuntime().availableProcessors() / 4);
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final long SAVE_NANOS = TimeUnit.MINUTES.toNanos(1);
	/** So often coarse tiles follow while more and more chunks come. */
	private static final long SETTLE_NANOS = TimeUnit.SECONDS.toNanos(1);
	/** So long those that somebody waits for hold up the world on the disk. Whoever never stops asking would keep it from all others. */
	private static final long MOST_PATIENCE_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
	/** Bytes of tiles that stay in memory while there is much to do. */
	private static final long MEMORY = 24L << 20;
	/** Bytes that stay after a while in which there was nothing to do. */
	private static final long REST = 8L << 20;
	/** So many parts of the world are looked through ahead, so that nobody waits for the next one. */
	private static final int AHEAD = 2 * THREADS;
	private static final int TRIES = 50;
	private static final long RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

	/**
	 * Those that somebody waits for come first, and otherwise whoever was there first.
	 * @param tiles what it needs
	 */
	private record Task(boolean isUrgent, long number, LongList tiles, Runnable work) implements Comparable<Task> {
		@Override
		public int compareTo(Task other) {
			return isUrgent == other.isUrgent ? Long.compare(number, other.number) : isUrgent ? -1 : 1;
		}
	}

	private final PriorityBlockingQueue<Task> tasks = new PriorityBlockingQueue<>();
	private final AtomicLong lastTask = new AtomicLong();
	private final TileData.Storage store;
	/** Null for a world that is not on this computer. */
	private final Supply stored;
	/** Null if nobody makes new land. */
	private final Explorer explorer;
	private final boolean hasSky;
	private final int sea;
	private final TileData data;
	private final Helpers helpers = new Helpers(THREADS);
	/** They remember what they have learned about blocks. */
	private final ConcurrentLinkedQueue<ChunkScan> scans = new ConcurrentLinkedQueue<>();
	/** From the disk, in the same order as they were found. Only for the thread of this keeper. */
	private final ArrayDeque<CompletableFuture<List<Scanned>>> coming = new ArrayDeque<>();
	/** Chunks that came from the game while those on the disk are read, which may be older. Only for the thread of this keeper. */
	private final LongOpenHashSet loaded = new LongOpenHashSet();
	private final CountDownLatch end = new CountDownLatch(1);
	private volatile ChunkScan.Meaning meaning;
	private volatile ChunkPos player;
	private volatile boolean isClosing;
	/** Whether there was nothing left to do. */
	private volatile boolean isResting;
	private long lastSaved;
	private long lastSettled;
	private long lastRead;

	/**
	 * @param stored chunks that are on the disk already, or null
	 * @param explorer makes new ones, or null
	 * @param player where the player is
	 * @param sea as in {@link Caves}
	 * @param listener hears of every tile that is not the same any more, on another thread
	 * @param previous the {@link #end} of one that may still be busy with the same files, or null
	 */
	TileKeeper(TileData.Storage store, Supply stored, Explorer explorer, ChunkPos player, ChunkScan.Meaning meaning, boolean hasSky,
			int sea, LongConsumer listener, CountDownLatch previous) {
		this.store = store;
		this.stored = stored;
		this.explorer = explorer;
		this.player = player;
		this.meaning = meaning;
		this.hasSky = hasSky;
		this.sea = sea;
		data = new TileData(store, helpers, listener, MEMORY);
		var thread = new Thread(() -> work(previous), "Damascium horizon");
		thread.setDaemon(true);
		thread.start();
	}

	/** @return for work that belongs to this and may wait */
	Executor helpers() {
		return helpers;
	}

	void playerMoved(ChunkPos player) {
		this.player = player;
	}

	/** Blocks look different from now on. */
	void change(ChunkScan.Meaning meaning) {
		this.meaning = meaning;
	}

	private void add(boolean isUrgent, LongList tiles, Runnable work) {
		tasks.add(new Task(isUrgent, lastTask.incrementAndGet(), tiles, work));
	}

	/** @return null if there is still nothing to do after so long */
	private Runnable poll(long nanos) throws InterruptedException {
		var task = tasks.poll(nanos, TimeUnit.NANOSECONDS);
		if (task == null) {
			return null;
		}
		return () -> {
			fetch(task);
			task.work.run();
		};
	}

	/** Where one tile has to be read from the disk, those for the next ones that somebody waits for can be read as well. */
	private void fetch(Task first) {
		if (!data.hasAll(first.tiles)) {
			var needed = new LongLinkedOpenHashSet(first.tiles);
			tasks.stream().filter(Task::isUrgent).sorted().forEach(task -> needed.addAll(task.tiles));
			data.fetchFirst(needed);
		}
	}

	void scan(ChunkBlocks chunk) {
		scan(new Supply.Found(chunk.pos(), chunk));
	}

	void scan(Supply.Found chunk) {
		add(false, LongList.of(), () -> takeLoaded(List.of(scanned(chunk))));
	}

	/** The same for many, which may get lost if this closes meanwhile. */
	void scan(List<ChunkBlocks> chunks) {
		CompletableFuture.supplyAsync(() -> chunks.stream().map(chunk -> scanned(new Supply.Found(chunk.pos(), chunk))).toList(), helpers)
				.whenComplete((found, failure) -> add(false, LongList.of(), () -> {
					if (failure != null) {
						throw new CompletionException(failure);
					}
					takeLoaded(found);
				}));
	}

	private void takeLoaded(List<Scanned> chunks) {
		if (isReading()) {
			chunks.forEach(chunk -> loaded.add(chunk.pos().toLong()));
		}
		data.put(chunks);
	}

	/** Whether anything from the disk is still to come. */
	private boolean isReading() {
		return stored != null && !(stored.isDone() && coming.isEmpty());
	}

	/**
	 * Does something with the tiles before anything else that is left to do.
	 * @param tiles what it needs. It may do without, but takes longer then
	 */
	void now(Consumer<TileData> task, long... tiles) {
		add(true, LongList.of(tiles), () -> task.accept(data));
	}

	/** The world may change a chunk while somebody looks through it, and the textures may be on their way to be replaced. */
	private Scanned scanned(Supply.Found chunk) {
		for (int i = 1;; i++) {
			try {
				var known = scans.poll();
				var scan = known != null && known.meaning == meaning ? known : new ChunkScan(meaning, hasSky, sea);
				var found = new Scanned(chunk.pos(), scan.scan(chunk.blocks()));
				scans.add(scan);
				return found;
			} catch (RuntimeException changedMeanwhile) {
				if (i == TRIES) {
					throw changedMeanwhile;
				}
				LockSupport.parkNanos(RETRY_NANOS);
			}
		}
	}

	private void takeStored() {
		try {
			while (coming.size() < AHEAD && !stored.isDone()) {
				var chunks = stored.next(player, pos -> data.isKnown(pos.x, pos.z));
				if (chunks.isEmpty()) {
					break;
				}
				coming.add(CompletableFuture
						.supplyAsync(() -> chunks.stream().map(this::scanStored).flatMap(Optional::stream).toList(), helpers));
			}
			takeComing();
		} finally {
			lastRead = System.nanoTime();
		}
	}

	/** Waits for the first ones and takes everything else that is there by then. */
	private void takeComing() {
		var chunks = new ArrayList<Scanned>();
		while (!coming.isEmpty() && (chunks.isEmpty() || coming.peek().isDone())) {
			chunks.addAll(coming.remove().join());
		}
		chunks.removeIf(chunk -> loaded.contains(chunk.pos().toLong()));
		data.put(chunks);
	}

	/** @return empty if the chunk is not finished or damaged */
	private Optional<Scanned> scanStored(Supply.Chunk stored) {
		try {
			return stored.read(this::scanned);
		} catch (RuntimeException damaged) {
			LOG.warn("Far away, a chunk is left out because it cannot be read", damaged);
			return Optional.empty();
		}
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
		add(false, LongList.of(), () -> {});
	}

	/** Opens once everything is stored. To wait for that, nobody has to hold on to the keeper itself, which has the whole world. */
	CountDownLatch end() {
		return end;
	}

	/** Waits for the {@link #end}, but not forever. */
	static void await(CountDownLatch end, long millis) {
		try {
			if (!end.await(millis, TimeUnit.MILLISECONDS)) {
				LOG.warn("Far terrain takes long to store, what is missing comes back with the next visit");
			}
		} catch (InterruptedException enough) {
			Thread.currentThread().interrupt();
		}
	}

	private void work(CountDownLatch previous) {
		ThreadPriority.stepBack();
		try {
			if (previous != null) {
				previous.await();
			}
			lastSaved = System.nanoTime();
			lastSettled = lastSaved;
			lastRead = lastSaved;
			while (!isClosing || !tasks.isEmpty()) {
				goOn();
			}
		} catch (InterruptedException stop) {
			isClosing = true;
		} finally {
			finish();
			end.countDown();
		}
	}

	private void goOn() throws InterruptedException {
		try {
			var task = nextTask();
			if (task != null) {
				task.run();
			}
			long now = System.nanoTime();
			if (now - lastSettled > SETTLE_NANOS) {
				lastSettled = now;
				data.settle();
			}
			if (now - lastSaved > SAVE_NANOS) {
				lastSaved = now;
				save();
				if (task == null) {
					data.shrink(REST);
				}
			}
		} catch (RuntimeException failure) {
			LOG.error("A part of the far terrain is missing", failure);
		}
	}

	private void finish() {
		try (store; stored) {
			save();
		} catch (RuntimeException failure) {
			LOG.error("Far terrain is not stored completely", failure);
		} finally {
			helpers.close();
		}
	}

	private void save() {
		while (!coming.isEmpty()) {
			takeComing();
		}
		data.save();
		// Otherwise nobody would look again for what is missing
		if (stored != null && store.isSafe()) {
			stored.stored();
		}
	}

	/**
	 * What somebody waits for goes first, then what is on the disk, then what nobody has seen.
	 * @return null if nothing came for a while
	 */
	private Runnable nextTask() throws InterruptedException {
		if (!isClosing && System.nanoTime() - lastRead > MOST_PATIENCE_NANOS && isReading()) {
			return this::takeStored;
		}
		var task = poll(0);
		if (task != null || isClosing) {
			return task;
		}
		if (isReading()) {
			return this::takeStored;
		}
		if (!loaded.isEmpty()) {
			loaded.clear();
			loaded.trim();
		}
		var exploring = explorer == null ? Explorer.Progress.DONE : explorer.advance(player, pos -> data.isKnown(pos.x, pos.z), this::scan);
		if (exploring != Explorer.Progress.DONE) {
			return exploring == Explorer.Progress.WAITS ? poll(SETTLE_NANOS) : null;
		}
		data.settle();
		scans.clear();
		isResting = true;
		task = poll(SAVE_NANOS);
		isResting = false;
		return task;
	}
}
