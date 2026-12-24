package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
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
	private boolean isOpen = true;

	private final WorldImport.Source source = new WorldImport.Source() {
		@Override
		public CompletableFuture<Optional<CompoundTag>> read(ChunkPos pos) {
			asked.add(pos);
			if (damaged.contains(pos)) {
				return CompletableFuture.failedFuture(new IOException("damaged"));
			}
			var tag = new CompoundTag();
			tag.putLong("pos", pos.toLong());
			// Every other chunk is there
			return CompletableFuture.completedFuture((pos.x + pos.z & 1) == 0 ? Optional.of(tag) : Optional.empty());
		}

		@Override
		public boolean isOpen() {
			return isOpen;
		}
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

	private static List<ChunkPos> takeAll(WorldImport world, Predicate<ChunkPos> isKnown) {
		var found = new ArrayList<ChunkPos>();
		while (!world.isDone()) {
			world.next(PLAYER, isKnown).forEach(chunk -> found.add(chunk.read().orElseThrow().pos()));
		}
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

	@Test
	void stopsWithTheWorld() {
		var world = start();
		world.next(PLAYER, pos -> false);
		isOpen = false;
		assertTrue(world.isDone());
	}

	@Test
	void aWorldWithoutFilesHasNothing() {
		assertTrue(new WorldImport(folder.resolve("nowhere"), folder.resolve("list.txt"), source, WorldImportTest::read).isDone());
	}
}
