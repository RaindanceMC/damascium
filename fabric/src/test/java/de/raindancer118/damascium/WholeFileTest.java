package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WholeFileTest {
	@TempDir
	Path folder;

	private List<Path> files() throws IOException {
		try (var files = Files.list(folder)) {
			return files.toList();
		}
	}

	@Test
	void makesTheFolderAsWell() throws IOException {
		var file = folder.resolve("a/b/c.txt");
		WholeFile.write(file, "new");
		assertEquals("new", Files.readString(file));
		assertEquals(List.of(folder.resolve("a")), files());
	}

	@Test
	void nobodyEverReadsHalfOfIt() throws IOException {
		var file = folder.resolve("file");
		var one = "1".repeat(300_000);
		var two = "2".repeat(200_000);
		WholeFile.write(file, one);
		var writing = CompletableFuture.runAsync(() -> {
			for (int i = 0; i < 200; i++) {
				try {
					WholeFile.write(file, i % 2 == 0 ? two : one);
				} catch (IOException failure) {
					throw new AssertionError(failure);
				}
			}
		});
		while (!writing.isDone()) {
			var found = Files.readString(file);
			assertTrue(found.equals(one) || found.equals(two), () -> found.length() + " letters");
		}
		writing.join();
		assertEquals(List.of(file), files());
	}

	@Test
	void leavesNothingBehindIfItFails() throws IOException {
		var inTheWay = folder.resolve("file");
		Files.createDirectories(inTheWay.resolve("something"));
		assertThrows(IOException.class, () -> WholeFile.write(inTheWay, "new"));
		assertEquals(List.of(inTheWay), files());
	}

	/** Some players have their settings somewhere else, and only links to them in the folder of the game. */
	@Test
	void followsLinks() throws IOException {
		var link = folder.resolve("link");
		var file = folder.resolve("elsewhere/file");
		WholeFile.write(file, "old");
		Files.createSymbolicLink(link, file);
		WholeFile.write(link, "new");
		assertTrue(Files.isSymbolicLink(link));
		assertEquals("new", Files.readString(file));
	}
}
