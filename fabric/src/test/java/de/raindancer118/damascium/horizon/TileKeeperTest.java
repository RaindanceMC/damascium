package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
		return new TileKeeper(disk, stored, null, PLAYER, new Cells(1, 1), true, tile -> {}, previous);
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
