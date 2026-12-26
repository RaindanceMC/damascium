package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class TileDataTest {
	private static final int CHUNK = ChunkScan.SIDE;
	private static final int HEIGHT = 12;

	/** Remembers in which order it was asked to store tiles. */
	private static final class Disk implements TileData.Storage {
		final Map<Long, Columns> tiles = new HashMap<>();
		int lastLevel = TileKey.HIGHEST_LEVEL;

		@Override
		public Columns read(long tile) {
			return tiles.get(tile);
		}

		@Override
		public void write(long tile, Columns columns) {
			assertTrue(TileKey.level(tile) <= lastLevel, "the finer ones have to come last");
			lastLevel = TileKey.level(tile);
			tiles.put(tile, columns);
		}
	}

	private final Random random = new Random(17);
	private final Disk disk = new Disk();
	private final Helpers helpers = new Helpers(3);
	private final Set<Long> changed = new HashSet<>();

	private TileData data(long bytes) {
		return new TileData(disk, helpers, changed::add, bytes);
	}

	/** Some with plants. */
	private Columns chunk() {
		var columns = Cells.columns(random, CHUNK, HEIGHT);
		return random.nextBoolean() ? columns : Cells.grown(columns, random, HEIGHT);
	}

	private static void put(TileData data, int x, int z, Columns chunk) {
		data.put(List.of(new TileData.Scanned(new ChunkPos(x, z), chunk)));
	}

	@Test
	void aTileTellsWhichChunksItKnows() {
		var data = data(Long.MAX_VALUE);
		put(data, 1, 2, chunk());
		put(data, 3, 0, chunk());
		data.settle();
		assertEquals(1 << 2 * 4 + 1 | 1 << 3, data.get(TileKey.of(0, 0, 0)).knownCells(4));
		// Four chunks belong to each cell of the next level
		assertEquals(0, data.get(TileKey.of(1, 0, 0)).knownCells(4));
		for (int i = 0; i < 4; i++) {
			put(data, 4 + i % 2, 6 + i / 2, chunk());
		}
		data.settle();
		assertEquals(1 << 3 * 4 + 2, data.get(TileKey.of(1, 0, 0)).knownCells(4));
	}

	@Test
	void manyAtOnceAreTheSameAsOneAfterTheOther() {
		var together = data(Long.MAX_VALUE);
		var alone = data(Long.MAX_VALUE);
		var chunks = new ArrayList<TileData.Scanned>();
		for (int i = 0; i < 40; i++) {
			chunks.add(new TileData.Scanned(new ChunkPos(random.nextInt(-9, 9), random.nextInt(-9, 9)), chunk()));
		}
		together.put(chunks);
		chunks.forEach(chunk -> alone.put(List.of(chunk)));
		together.settle();
		alone.settle();
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			for (int i = 0; i < 36; i++) {
				long tile = TileKey.of(level, i % 6 - 3, i / 6 - 3);
				assertEquals(alone.get(tile), together.get(tile));
			}
		}
	}

	/** @return a part of the columns of a tile */
	private static Columns part(Columns tile, int x, int z, int side) {
		var to = new Columns.Writer(side);
		for (int i = 0; i < side * side; i++) {
			to.copyColumn(tile, (z + i / side) * tile.side + x + i % side);
		}
		return to.finish(tile.plants == null ? null : part(tile.plants, x, z, side));
	}

	@Test
	void allLevelsFollowFromTheChunks() {
		var data = data(Long.MAX_VALUE);
		var chunks = new HashMap<Long, Columns>();
		for (int i = 0; i < 60; i++) {
			int x = random.nextInt(-9, 9);
			int z = random.nextInt(-9, 9);
			var chunk = chunk();
			put(data, x, z, chunk);
			chunks.put(TileKey.of(0, x, z), chunk);
			if (random.nextInt(9) == 0) {
				data.settle();
			}
		}
		data.settle();
		chunks.forEach((place, chunk) -> {
			int blockX = TileKey.x(place) * CHUNK;
			int blockZ = TileKey.z(place) * CHUNK;
			var tile = data.get(TileKey.at(0, blockX, blockZ));
			assertEquals(chunk, part(tile, Math.floorMod(blockX, TileKey.SIDE), Math.floorMod(blockZ, TileKey.SIDE), CHUNK));
			for (int level = 1; level <= TileKey.HIGHEST_LEVEL; level++) {
				checkMerged(data, TileKey.at(level, blockX, blockZ));
			}
		});
		assertNull(data.get(TileKey.at(0, 5000, 5000)));
	}

	private static void checkMerged(TileData data, long tile) {
		var four = Columns.unknown(2 * TileKey.SIDE);
		for (int i = 0; i < 4; i++) {
			var finer = data.get(TileKey.child(tile, i));
			four = finer == null ? four : Cells.with(four, (i & 1) * TileKey.SIDE, (i >> 1) * TileKey.SIDE, finer);
		}
		assertEquals(new TileMerger().merge(four, TileKey.level(tile) - 1), data.get(tile));
	}

	@Test
	void littleMemoryOnlyMeansMoreReading() {
		var tight = data(200_000);
		var roomy = new TileData(new Disk(), helpers, tile -> {}, Long.MAX_VALUE);
		for (int i = 0; i < 80; i++) {
			int x = random.nextInt(-20, 20);
			int z = random.nextInt(-20, 20);
			var chunk = chunk();
			disk.lastLevel = TileKey.HIGHEST_LEVEL;
			put(tight, x, z, chunk);
			put(roomy, x, z, chunk);
		}
		tight.settle();
		roomy.settle();
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			for (int i = 0; i < 25; i++) {
				long tile = TileKey.of(level, i % 5 - 2, i / 5 - 2);
				disk.lastLevel = TileKey.HIGHEST_LEVEL;
				assertEquals(roomy.get(tile), tight.get(tile));
			}
		}
	}

	@Test
	void nobodyHearsOfAChunkThatIsStillTheSame() {
		var data = data(Long.MAX_VALUE);
		var chunk = chunk();
		put(data, 3, -4, chunk);
		data.save();
		assertEquals(TileKey.HIGHEST_LEVEL + 1, changed.size());
		assertEquals(changed, disk.tiles.keySet());
		changed.clear();
		disk.tiles.clear();
		put(data, 3, -4, chunk);
		data.save();
		assertTrue(changed.isEmpty());
		assertTrue(disk.tiles.isEmpty());
	}

	@Test
	void aTileFromSomebodyElseStaysAlone() {
		var data = data(Long.MAX_VALUE);
		put(data, 0, 0, chunk());
		data.settle();
		long tile = TileKey.at(2, 0, 0);
		var coarser = data.get(TileKey.parent(tile));
		changed.clear();
		var theirs = Cells.columns(random, TileKey.SIDE, HEIGHT);
		data.replace(tile, theirs);
		data.save();
		assertEquals(Set.of(tile), changed);
		assertEquals(theirs, disk.tiles.get(tile));
		assertEquals(coarser, data.get(TileKey.parent(tile)));
	}
}
