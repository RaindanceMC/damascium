package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreparedTest {
	@TempDir
	Path game;
	private Path folder;

	@BeforeEach
	void twoPrograms() throws IOException {
		folder = game.resolve("cache");
		Prepared.write(folder, "state", List.of("a.bin", "b.bin"));
		Files.createFile(folder.resolve("a.bin"));
		Files.createFile(folder.resolve("b.bin"));
	}

	@Test
	void nothingIsPreparedInTheBeginning() throws IOException {
		assertNull(Prepared.read(game, "state"));
	}

	@Test
	void isCompleteWithAllFiles() throws IOException {
		assertEquals(List.of("a.bin", "b.bin"), Prepared.read(folder, "state"));
	}

	@Test
	void anotherPackOrDriverStartsOver() throws IOException {
		assertNull(Prepared.read(folder, "other"));
	}

	@Test
	void aMissingFileStartsOver() throws IOException {
		Files.delete(folder.resolve("b.bin"));
		assertNull(Prepared.read(folder, "state"));
	}

	@Test
	void anEmptyFileStartsOver() throws IOException {
		Files.write(folder.resolve("prepared.txt"), new byte[0]);
		assertNull(Prepared.read(folder, "state"));
	}
}
