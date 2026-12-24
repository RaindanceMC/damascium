package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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
	private final Set<Long> changed = new HashSet<>();

	private TileData data(long bytes) {
		return new TileData(disk, changed::add, bytes);
	}

	/** @return a part of the columns of a tile */
	private static Columns part(Columns tile, int x, int z, int side) {
		var to = new Columns.Writer(side);
		for (int i = 0; i < side * side; i++) {
			to.copyColumn(tile, (z + i / side) * tile.side + x + i % side);
		}
		return to.finish();
	}

	@Test
	void allLevelsFollowFromTheChunks() {
		var data = data(Long.MAX_VALUE);
		var chunks = new HashMap<Long, Columns>();
		for (int i = 0; i < 60; i++) {
			int x = random.nextInt(-9, 9);
			int z = random.nextInt(-9, 9);
			var chunk = Cells.columns(random, CHUNK, HEIGHT);
			data.put(x, z, chunk);
			chunks.put(TileKey.of(0, x, z), chunk);
			if (random.nextInt(9) == 0) {
				data.settle();
			}
		}
		data.settle();
		chunks.forEach((place, chunk) -> {
			int blockX = TileKey.x(place) * CHUNK;
			int blockZ = TileKey.z(place) * CHUNK;
			var expected = chunk;
			for (int level = 0; level <= 4; level++) {
				var tile = data.get(TileKey.at(level, blockX, blockZ));
				int x = Math.floorMod(blockX >> level, TileKey.SIDE);
				int z = Math.floorMod(blockZ >> level, TileKey.SIDE);
				assertEquals(expected, part(tile, x, z, CHUNK >> level));
				expected = level < 4 ? new TileMerger().merge(expected) : null;
			}
		});
		assertNull(data.get(TileKey.at(0, 5000, 5000)));
	}

	@Test
	void littleMemoryOnlyMeansMoreReading() {
		var tight = data(200_000);
		var roomy = new TileData(new Disk(), tile -> {}, Long.MAX_VALUE);
		for (int i = 0; i < 80; i++) {
			int x = random.nextInt(-20, 20);
			int z = random.nextInt(-20, 20);
			var chunk = Cells.columns(random, CHUNK, HEIGHT);
			disk.lastLevel = TileKey.HIGHEST_LEVEL;
			tight.put(x, z, chunk);
			roomy.put(x, z, chunk);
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
		var chunk = Cells.columns(random, CHUNK, HEIGHT);
		data.put(3, -4, chunk);
		data.save();
		assertEquals(TileKey.HIGHEST_LEVEL + 1, changed.size());
		assertEquals(changed, disk.tiles.keySet());
		changed.clear();
		disk.tiles.clear();
		data.put(3, -4, chunk);
		data.save();
		assertTrue(changed.isEmpty());
		assertTrue(disk.tiles.isEmpty());
	}

	@Test
	void aTileFromSomebodyElseStaysAlone() {
		var data = data(Long.MAX_VALUE);
		data.put(0, 0, Cells.columns(random, CHUNK, HEIGHT));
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
