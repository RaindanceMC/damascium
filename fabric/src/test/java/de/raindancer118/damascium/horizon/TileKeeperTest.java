package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class TileKeeperTest {
	private static final ChunkPos PLAYER = new ChunkPos(0, 0);
	private static final long TILE = TileKey.of(0, 3, -4);

	/** Keeps tiles in memory. */
	private static class Disk implements TileData.Storage {
		final Map<Long, Columns> tiles = new ConcurrentHashMap<>();
		final AtomicInteger closed = new AtomicInteger();

		@Override
		public Columns read(long tile) {
			return tiles.get(tile);
		}

		@Override
		public void write(long tile, Columns columns) {
			tiles.put(tile, columns);
		}

		@Override
		public void close() {
			closed.incrementAndGet();
		}
	}

	private final Random random = new Random(71);
	private final Disk disk = new Disk();

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static TileKeeper keeper(TileData.Storage disk, Supply stored, CountDownLatch previous) {
		return new TileKeeper(disk, stored, null, PLAYER, new Cells(1, 1), true, 0, tile -> {}, previous);
	}

	private Columns tile() {
		return Cells.columns(random, TileKey.SIDE, 9);
	}

	private static boolean isOver(TileKeeper keeper) throws InterruptedException {
		keeper.close();
		return keeper.end().await(10, TimeUnit.SECONDS);
	}

	@Test
	void storesEverythingBeforeItEnds() throws InterruptedException {
		var keeper = keeper(disk, null, null);
		var tile = tile();
		keeper.now(data -> data.replace(TILE, tile));
		assertTrue(isOver(keeper));
		assertEquals(tile, disk.tiles.get(TILE));
		assertEquals(1, disk.closed.get());
	}

	/** It would write the same line into the log until the disk is full. */
	@Test
	void endsEvenIfNothingCanBeStored() throws InterruptedException {
		var tries = new AtomicInteger();
		var full = new Disk() {
			@Override
			public void write(long tile, Columns columns) {
				tries.incrementAndGet();
				throw new IllegalStateException("full");
			}
		};
		var keeper = keeper(full, null, null);
		var tile = tile();
		keeper.now(data -> data.replace(TILE, tile));
		assertTrue(isOver(keeper));
		assertEquals(1, tries.get());
		assertEquals(1, full.closed.get());
	}

	/** The renderer asks for what is near first. */
	@Test
	void whoAsksFirstGetsItFirst() throws InterruptedException {
		var before = new CountDownLatch(1);
		var keeper = keeper(disk, null, before);
		var order = new ArrayList<Integer>();
		for (int i = 0; i < 9; i++) {
			int number = i;
			keeper.now(data -> order.add(number));
		}
		before.countDown();
		assertTrue(isOver(keeper));
		assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8), order);
	}

	/** What is read ahead has to be there still when its turn comes. */
	@Test
	void readsNothingAgainAndAgain() throws InterruptedException {
		var reads = new AtomicInteger();
		// Most of what stays in memory is full with 60 of them
		var large = Cells.columns(random, TileKey.SIDE, 60);
		var many = new Disk() {
			@Override
			public Columns read(long tile) {
				reads.incrementAndGet();
				return large;
			}
		};
		assertTrue(large.size() * 8L > 300_000, large.size() + " runs");
		var before = new CountDownLatch(1);
		var keeper = keeper(many, null, before);
		for (int i = 0; i < 200; i++) {
			long tile = TileKey.of(0, i, 0);
			long next = TileKey.of(0, i + 1, 0);
			keeper.now(data -> {
				data.get(tile);
				data.get(next);
			}, tile, next);
		}
		before.countDown();
		assertTrue(isOver(keeper));
		assertEquals(201, reads.get(), 10);
	}

	/** The game stores a chunk long after it has changed, so what is on the disk may be older than what the player sees. */
	@Test
	void whatIsLoadedIsNewerThanTheDisk() throws InterruptedException {
		var pos = new ChunkPos(5, 5);
		var isLoaded = new CountDownLatch(1);
		var isTaken = new CountDownLatch(1);
		var world = new Supply() {
			int asked;

			@Override
			public boolean isDone() {
				return asked == 2;
			}

			/** First any other chunk, then the same one, which takes until the loaded one is there. */
			@Override
			public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
				boolean isFirst = asked++ == 0;
				return List.of(scanner -> {
					await(isFirst ? isLoaded : isTaken);
					return Optional.of(scanner.apply(new Supply.Found(isFirst ? new ChunkPos(60, 60) : pos, rock(3))));
				});
			}
		};
		var keeper = keeper(disk, world, null);
		var loaded = rock(9);
		keeper.scan(new Supply.Found(pos, new ChunkScan.Blocks() {
			@Override
			public int height() {
				isTaken.countDown();
				return loaded.height();
			}

			@Override
			public int state(int x, int y, int z) {
				return loaded.state(x, y, z);
			}

			@Override
			public int light(int x, int y, int z) {
				return loaded.light(x, y, z);
			}

			@Override
			public int biome(int x, int y, int z) {
				return loaded.biome(x, y, z);
			}

			@Override
			public boolean isSky(int section) {
				return loaded.isSky(section);
			}
		}));
		isLoaded.countDown();
		assertTrue(isOver(keeper));

		var expected = new Disk();
		var plain = keeper(expected, null, null);
		plain.scan(new Supply.Found(pos, rock(9)));
		assertTrue(isOver(plain));
		long tile = TileKey.at(0, pos.getMinBlockX(), pos.getMinBlockZ());
		assertEquals(expected.tiles.get(tile), disk.tiles.get(tile));
	}

	/** On a server, one player could keep the land from all others. */
	@Test
	void whoeverAsksWithoutABreakDoesNotStopTheReading() throws InterruptedException {
		var isRead = new CountDownLatch(1);
		var world = new Supply() {
			boolean isAsked;

			@Override
			public boolean isDone() {
				return isAsked;
			}

			@Override
			public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
				isAsked = true;
				return List.of(scanner -> {
					isRead.countDown();
					return Optional.empty();
				});
			}
		};
		var before = new CountDownLatch(1);
		var keeper = keeper(disk, world, before);
		var goesOn = new AtomicBoolean(true);
		askAgain(keeper, goesOn);
		before.countDown();
		assertTrue(isRead.await(5, TimeUnit.SECONDS));
		goesOn.set(false);
		assertTrue(isOver(keeper));
	}

	private static void askAgain(TileKeeper keeper, AtomicBoolean goesOn) {
		keeper.now(data -> {
			if (goesOn.get()) {
				askAgain(keeper, goesOn);
			}
		});
	}

	/** @return rock up to this height */
	private static Cells rock(int height) {
		var cells = new Cells(ChunkScan.SIDE, 16);
		for (int i = 0; i < ChunkScan.SIDE * ChunkScan.SIDE * height; i++) {
			cells.set(i % ChunkScan.SIDE, i / (ChunkScan.SIDE * ChunkScan.SIDE), i / ChunkScan.SIDE % ChunkScan.SIDE, 1);
		}
		return cells;
	}

	private static void await(CountDownLatch latch) {
		try {
			assertTrue(latch.await(10, TimeUnit.SECONDS));
		} catch (InterruptedException stop) {
			throw new IllegalStateException(stop);
		}
	}

	@Test
	void waitsForTheOneBefore() throws InterruptedException {
		var before = new CountDownLatch(1);
		var asked = new CountDownLatch(1);
		var keeper = keeper(disk, null, before);
		keeper.now(data -> asked.countDown());
		assertTrue(!asked.await(200, TimeUnit.MILLISECONDS));
		before.countDown();
		assertTrue(asked.await(10, TimeUnit.SECONDS));
		assertTrue(isOver(keeper));
	}

	/** Each has 24 MB of tiles and knows its world, and a player goes through many portals. */
	@Test
	void nobodyHoldsOnToThoseThatAreOver() throws InterruptedException {
		CountDownLatch end = null;
		WeakReference<TileKeeper> first = null;
		for (int i = 0; i < 3; i++) {
			var keeper = keeper(disk, null, end);
			assertTrue(isOver(keeper));
			end = keeper.end();
			first = first == null ? new WeakReference<>(keeper) : first;
		}
		for (int i = 0; i < 50 && first.get() != null; i++) {
			System.gc();
			Thread.sleep(20);
		}
		assertNotNull(end);
		assertNull(first.get());
	}
}
