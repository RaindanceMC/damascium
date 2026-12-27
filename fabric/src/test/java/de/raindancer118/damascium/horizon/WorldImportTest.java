package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.TileData.Scanned;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldImportTest {
	private static final ChunkPos PLAYER = new ChunkPos(40, 5);
	private static final int LONG_AGO = 1_000_000;

	@TempDir
	Path folder;
	private final Set<ChunkPos> asked = new LinkedHashSet<>();
	private final Set<ChunkPos> damaged = new HashSet<>();
	/** When these were written, all others long ago. */
	private final Map<ChunkPos, Integer> written = new HashMap<>();
	private int open;

	private final WorldImport.Source source = (x, z) -> {
		open++;
		return new WorldImport.Region() {
			@Override
			public int[] times() {
				var times = new int[RegionReader.SIDE * RegionReader.SIDE];
				Arrays.fill(times, LONG_AGO);
				written.forEach((pos, time) -> {
					if (pos.getRegionX() == x && pos.getRegionZ() == z) {
						times[pos.getRegionLocalZ() * RegionReader.SIDE + pos.getRegionLocalX()] = time;
					}
				});
				return times;
			}

			@Override
			public Optional<CompoundTag> read(ChunkPos pos) throws IOException {
				assertEquals(new ChunkPos(x, z), new ChunkPos(pos.getRegionX(), pos.getRegionZ()));
				asked.add(pos);
				if (damaged.contains(pos)) {
					throw new IOException("damaged");
				}
				var tag = new CompoundTag();
				tag.putLong("pos", pos.toLong());
				// Every other chunk is there
				return (pos.x + pos.z & 1) == 0 ? Optional.of(tag) : Optional.empty();
			}

			@Override
			public void close() {
				open--;
			}
		};
	};

	@BeforeEach
	void makeWorld() throws IOException {
		Files.createDirectories(folder.resolve("region"));
		for (var name : List.of("r.0.0.mca", "r.1.0.mca", "r.-3.2.mca", "notes.txt", "r.99999999999.0.mca")) {
			Files.createFile(folder.resolve("region").resolve(name));
		}
	}

	private static Optional<Supply.Found> read(CompoundTag chunk) {
		return Optional.of(new Supply.Found(new ChunkPos(chunk.getLong("pos")), null));
	}

	private WorldImport start() {
		return new WorldImport(folder.resolve("region"), folder.resolve("horizon/imported"), source, WorldImportTest::read);
	}

	private static Scanned scanned(Supply.Found chunk) {
		return new Scanned(chunk.pos(), null);
	}

	private List<ChunkPos> takeAll(WorldImport world) {
		var found = new ArrayList<ChunkPos>();
		while (!world.isDone()) {
			for (var chunk : world.next(PLAYER, pos -> false)) {
				try {
					chunk.read(WorldImportTest::scanned).ifPresent(any -> found.add(any.pos()));
				} catch (UncheckedIOException leftOut) {
					assertEquals("damaged", leftOut.getCause().getMessage());
				}
			}
		}
		world.stored();
		assertEquals(0, open);
		return found;
	}

	@Test
	void findsEveryChunkOnceAndNearOnesFirst() {
		var found = takeAll(start());
		assertEquals(3 * 512, found.size());
		assertEquals(found.size(), new HashSet<>(found).size());
		assertEquals(3 * 1024, asked.size());
		assertTrue(found.subList(0, 512).stream().allMatch(pos -> pos.getRegionX() == 1));
		assertTrue(found.subList(1024, 1536).stream().allMatch(pos -> pos.getRegionX() == -3));
	}

	/** So nobody has to come back to a tile. */
	@Test
	void chunksComeInSquares() {
		takeAll(start());
		var known = List.copyOf(asked);
		assertEquals(3 * 1024, known.size());
		for (int size = 2; size <= 32; size *= 2) {
			for (int i = 0; i < known.size(); i++) {
				var first = known.get(i / (size * size) * size * size);
				assertEquals(Math.floorDiv(first.x, size), Math.floorDiv(known.get(i).x, size));
				assertEquals(Math.floorDiv(first.z, size), Math.floorDiv(known.get(i).z, size));
			}
		}
	}

	@Test
	void looksThroughEachFileOnlyOnce() {
		takeAll(start());
		asked.clear();
		assertTrue(takeAll(start()).isEmpty());
		assertTrue(asked.isEmpty());
	}

	/** Whoever has played for a while without distant land has built something meanwhile. */
	@Test
	void comesBackForWhatHasChanged() {
		var changed = new ChunkPos(34, 6);
		takeAll(start());
		asked.clear();
		written.put(changed, LONG_AGO + 60);
		assertEquals(List.of(changed), takeAll(start()));
		assertEquals(Set.of(changed), asked);
		assertTrue(takeAll(start()).isEmpty());
	}

	/** Then the world is older than what is known of it. */
	@Test
	void comesBackAfterABackup() {
		var restored = new ChunkPos(-90, 70);
		written.put(restored, LONG_AGO + 60);
		takeAll(start());
		written.clear();
		assertEquals(List.of(restored), takeAll(start()));
	}

	/** The times are in seconds, and within the same one the game may write a chunk again. */
	@Test
	void comesBackForWhatWasWrittenJustNow() {
		var latest = new ChunkPos(4, 4);
		written.put(latest, (int) (System.currentTimeMillis() / 1000));
		takeAll(start());
		assertEquals(List.of(latest), takeAll(start()));
	}

	/** Some tools do not care about times. */
	@Test
	void readsFilesWithoutTimes() {
		var pos = new ChunkPos(0, 0);
		written.put(pos, 0);
		assertTrue(takeAll(start()).contains(pos));
		assertTrue(takeAll(start()).isEmpty());
	}

	@Test
	void damagedTimesMeanEverythingAgain() throws IOException {
		int all = takeAll(start()).size();
		try (var files = Files.list(folder.resolve("horizon/imported"))) {
			for (var file : files.toList()) {
				Files.write(file, new byte[100]);
			}
		}
		assertEquals(all, takeAll(start()).size());
		assertTrue(takeAll(start()).isEmpty());
	}

	@Test
	void comesBackForWhatCouldNotBeRead() {
		var bad = new ChunkPos(2, 2);
		damaged.add(bad);
		assertFalse(takeAll(start()).contains(bad));
		damaged.clear();
		assertEquals(List.of(bad), takeAll(start()));
	}

	/** Its blocks may need textures that are not there yet. */
	@Test
	void comesBackForWhatNobodyCouldUse() {
		var world = start();
		while (!world.isDone()) {
			for (var chunk : world.next(PLAYER, pos -> false)) {
				try {
					chunk.read(found -> {
						if (found.pos().equals(new ChunkPos(2, 2))) {
							throw new IllegalStateException("no textures");
						}
						return scanned(found);
					});
				} catch (IllegalStateException tooEarly) {
					assertEquals("no textures", tooEarly.getMessage());
				}
			}
		}
		world.stored();
		assertEquals(List.of(new ChunkPos(2, 2)), takeAll(start()));
	}

	/** Otherwise a crash could leave holes for ever. */
	@Test
	void nothingIsDoneBeforeItIsStored() {
		var world = start();
		while (!world.isDone()) {
			world.next(PLAYER, pos -> false).forEach(chunk -> chunk.read(WorldImportTest::scanned));
		}
		assertEquals(3 * 512, takeAll(start()).size());
		world.stored();
		assertTrue(takeAll(start()).isEmpty());
	}

	@Test
	void closesTheFileInTheMiddle() {
		var world = start();
		world.next(PLAYER, pos -> false);
		assertEquals(1, open);
		world.close();
		assertEquals(0, open);
		world.stored();
		assertEquals(3 * 512, takeAll(start()).size());
	}

	/** Several parts of the world are on their way at the same time. */
	@Test
	void aFileStaysOpenUntilItsLastChunkIsRead() {
		var world = start();
		var chunks = new ArrayList<Supply.Chunk>();
		while (!world.isDone()) {
			chunks.addAll(world.next(PLAYER, pos -> false));
		}
		assertEquals(3, open);
		for (var chunk : chunks) {
			assertTrue(open > 0);
			chunk.read(WorldImportTest::scanned);
		}
		assertEquals(0, open);
	}

	@Test
	void aWorldWithoutFilesHasNothing() {
		assertTrue(new WorldImport(folder.resolve("nowhere"), folder.resolve("times"), source, WorldImportTest::read).isDone());
	}
}
