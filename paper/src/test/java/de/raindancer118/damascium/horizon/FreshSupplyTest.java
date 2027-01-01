package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FreshSupplyTest {
	@TempDir
	Path files;
	private long now;
	private boolean isWanted = true;
	private int opened;
	private int closed;

	private final class Once implements Supply {
		boolean isDone;

		@Override
		public boolean isDone() {
			return isDone;
		}

		@Override
		public List<Chunk> next(ChunkPos player, Predicate<ChunkPos> isKnown) {
			isDone = true;
			return List.of();
		}

		@Override
		public void close() {
			closed++;
		}
	}

	private FreshSupply supply;

	@BeforeEach
	void open() throws IOException {
		write("r.0.0.mca", 1);
		supply = new FreshSupply(() -> {
			opened++;
			return new Once();
		}, files, () -> isWanted, () -> now);
	}

	private void write(String name, long second) throws IOException {
		var file = files.resolve(name);
		Files.writeString(file, "x");
		Files.setLastModifiedTime(file, FileTime.from(second, TimeUnit.SECONDS));
	}

	private void readAll() {
		while (!supply.isDone()) {
			supply.next(new ChunkPos(0, 0), pos -> false);
		}
	}

	private void wait(int seconds) {
		now += TimeUnit.SECONDS.toNanos(seconds);
	}

	@Test
	void readsAgainOnceTheServerHasWritten() throws IOException {
		readAll();
		supply.stored();
		wait(120);
		assertTrue(supply.isDone());
		assertEquals(1, opened);
		write("r.0.0.mca", 2);
		wait(120);
		assertFalse(supply.isDone());
		assertEquals(2, opened);
		assertEquals(1, closed);
		readAll();
		supply.stored();
		write("r.0.1.mca", 1);
		wait(120);
		assertFalse(supply.isDone(), "A new file counts as well");
	}

	@Test
	void doesNotLookAllTheTime() throws IOException {
		readAll();
		supply.stored();
		wait(120);
		assertTrue(supply.isDone());
		write("r.0.0.mca", 2);
		wait(1);
		assertTrue(supply.isDone());
	}

	@Test
	void nobodyAsksNobodyReads() throws IOException {
		readAll();
		supply.stored();
		isWanted = false;
		write("r.0.0.mca", 2);
		wait(120);
		assertTrue(supply.isDone());
		isWanted = true;
		assertFalse(supply.isDone());
	}

	/** Otherwise everything would be read twice. */
	@Test
	void waitsUntilTheLastRoundIsStored() throws IOException {
		readAll();
		write("r.0.0.mca", 2);
		wait(120);
		assertTrue(supply.isDone());
		supply.stored();
		assertFalse(supply.isDone());
	}

	@Test
	void aWorldWithoutFilesIsFine() throws IOException {
		Files.delete(files.resolve("r.0.0.mca"));
		Files.delete(files);
		readAll();
		supply.stored();
		wait(120);
		assertTrue(supply.isDone());
	}
}
