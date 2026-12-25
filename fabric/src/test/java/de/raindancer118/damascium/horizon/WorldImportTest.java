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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldImportTest {
	private static final ChunkPos PLAYER = new ChunkPos(40, 5);

	@TempDir
	Path folder;
	private final Set<ChunkPos> asked = new HashSet<>();
	private final Set<ChunkPos> damaged = new HashSet<>();
	private int open;

	private final WorldImport.Source source = (x, z) -> {
		open++;
		return new WorldImport.Region() {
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
		for (var name : List.of("r.0.0.mca", "r.1.0.mca", "r.-3.2.mca", "notes.txt")) {
			Files.createFile(folder.resolve("region").resolve(name));
		}
	}

	private static Optional<Supply.Found> read(CompoundTag chunk) {
		return Optional.of(new Supply.Found(new ChunkPos(chunk.getLong("pos")), null));
	}

	private WorldImport start() {
		return new WorldImport(folder.resolve("region"), folder.resolve("horizon/imported.txt"), source, WorldImportTest::read);
	}

	private static Scanned scanned(Supply.Found chunk) {
		return new Scanned(chunk.pos(), null);
	}

	private List<ChunkPos> takeAll(WorldImport world, Predicate<ChunkPos> isKnown) {
		var found = new ArrayList<ChunkPos>();
		while (!world.isDone()) {
			for (var chunk : world.next(PLAYER, isKnown)) {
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
		var found = takeAll(start(), pos -> false);
		assertEquals(3 * 512, found.size());
		assertEquals(found.size(), new HashSet<>(found).size());
		assertEquals(3 * 1024, asked.size());
		assertTrue(found.subList(0, 512).stream().allMatch(pos -> pos.getRegionX() == 1));
		assertTrue(found.subList(1024, 1536).stream().allMatch(pos -> pos.getRegionX() == -3));
	}

	/** So nobody has to come back to a tile. */
	@Test
	void chunksComeInSquares() {
		var world = start();
		var known = new ArrayList<ChunkPos>();
		while (!world.isDone()) {
			world.next(PLAYER, pos -> !known.add(pos));
		}
		assertEquals(3 * 1024, new HashSet<>(known).size());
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
		takeAll(start(), pos -> false);
		asked.clear();
		assertTrue(start().isDone());
		assertTrue(asked.isEmpty());
	}

	@Test
	void leavesOutWhatIsKnown() {
		takeAll(start(), pos -> pos.getRegionX() == 0);
		assertTrue(asked.stream().noneMatch(pos -> pos.getRegionX() == 0));
	}

	@Test
	void comesBackForWhatCouldNotBeRead() {
		var bad = new ChunkPos(2, 2);
		damaged.add(bad);
		assertFalse(takeAll(start(), pos -> false).contains(bad));
		damaged.clear();
		asked.clear();
		assertTrue(takeAll(start(), pos -> false).contains(bad));
		assertTrue(asked.stream().allMatch(pos -> pos.getRegionX() == 0 && pos.getRegionZ() == 0));
	}

	/** Its blocks may need textures that are not there yet. */
	@Test
	void comesBackForWhatNobodyCouldUse() {
		var world = start();
		var used = new HashSet<ChunkPos>();
		while (!world.isDone()) {
			for (var chunk : world.next(PLAYER, pos -> false)) {
				try {
					chunk.read(found -> {
						if (found.pos().equals(new ChunkPos(2, 2))) {
							throw new IllegalStateException("no textures");
						}
						return scanned(found);
					}).ifPresent(any -> used.add(any.pos()));
				} catch (IllegalStateException tooEarly) {
					assertEquals("no textures", tooEarly.getMessage());
				}
			}
		}
		world.stored();
		assertEquals(List.of(new ChunkPos(2, 2)), takeAll(start(), used::contains));
	}

	/** Otherwise a crash could leave holes for ever. */
	@Test
	void nothingIsDoneBeforeItIsStored() {
		var world = start();
		while (!world.isDone()) {
			world.next(PLAYER, pos -> false);
		}
		assertFalse(start().isDone());
		world.stored();
		assertTrue(start().isDone());
	}

	@Test
	void closesTheFileInTheMiddle() {
		var world = start();
		world.next(PLAYER, pos -> false);
		assertEquals(1, open);
		world.close();
		assertEquals(0, open);
		world.stored();
		assertFalse(start().isDone());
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
		assertTrue(new WorldImport(folder.resolve("nowhere"), folder.resolve("list.txt"), source, WorldImportTest::read).isDone());
	}
}
