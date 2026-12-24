package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreparedTest {
	private static final String PACK = "Some pack: r5.zip";
	@TempDir
	Path game;
	private Path folder;

	@BeforeEach
	void twoPrograms() throws IOException {
		folder = game.resolve("cache");
		Prepared.write(folder, PACK, "state", Map.of("overworld", List.of("b.bin", "a.bin"), "nether", List.of("b.bin")));
		Files.createFile(folder.resolve("a.bin"));
		Files.createFile(folder.resolve("b.bin"));
	}

	@Test
	void nothingIsPreparedInTheBeginning() throws IOException {
		assertNull(Prepared.read(game, PACK, "state"));
	}

	@Test
	void isCompleteWithAllFiles() throws IOException {
		assertEquals(Set.of("a.bin", "b.bin"), Prepared.read(folder, PACK, "state"));
	}

	@Test
	void anotherPackOrDriverStartsOver() throws IOException {
		assertNull(Prepared.read(folder, PACK, "other"));
	}

	@Test
	void aMissingFileStartsOver() throws IOException {
		Files.delete(folder.resolve("b.bin"));
		assertNull(Prepared.read(folder, PACK, "state"));
	}

	@Test
	void anEmptyFileStartsOver() throws IOException {
		Files.write(folder.resolve(Prepared.list(PACK)), new byte[0]);
		assertNull(Prepared.read(folder, PACK, "state"));
	}

	/** So that it does not say it is ready after the next start. */
	@Test
	void remembersThatTheDriverRefusedAPack() throws IOException {
		Prepared.write(folder, PACK, "state" + Preparation.REFUSED, Map.of("overworld", List.of("a.bin")));
		assertNull(Prepared.read(folder, PACK, "state"));
		assertEquals(Set.of("a.bin"), Prepared.read(folder, PACK, "state" + Preparation.REFUSED));
	}

	@Test
	void everyPackHasItsOwnList() throws IOException {
		Prepared.write(folder, "another.zip", "other", Map.of("overworld", List.of("b.bin")));
		assertEquals(Set.of("a.bin", "b.bin"), Prepared.read(folder, PACK, "state"));
		assertEquals(Set.of("b.bin"), Prepared.read(folder, "another.zip", "other"));
	}

	@Test
	void guessesWhatADimensionNeedsEvenIfThePackHasChanged() throws IOException {
		Files.delete(folder.resolve("b.bin"));
		assertEquals(List.of("b.bin", "a.bin"), Prepared.guess(folder, PACK, "overworld"));
		assertEquals(List.of("b.bin"), Prepared.guess(folder, PACK, "nether"));
		assertEquals(List.of(), Prepared.guess(folder, PACK, "end"));
		assertEquals(List.of(), Prepared.guess(folder, "another.zip", "overworld"));
	}
}
