package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackFolderTest {
	@TempDir
	Path elsewhere;
	@TempDir
	Path folder;

	private Path zip(String name, String entry) throws IOException {
		var file = elsewhere.resolve(name);
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			zip.putNextEntry(new ZipEntry(entry));
			zip.write(1);
		}
		return file;
	}

	@Test
	void takesZipsWithShaders() throws IOException {
		assertEquals("Pack.zip", PackFolder.add(zip("Pack.zip", "shaders/final.fsh"), folder));
		assertEquals("Deep.zip", PackFolder.add(zip("Deep.zip", "Deep/shaders/final.fsh"), folder));
		assertTrue(Files.exists(folder.resolve("Pack.zip")));
	}

	@Test
	void leavesTheRestAlone() throws IOException {
		assertNull(PackFolder.add(zip("Textures.zip", "assets/minecraft/shaders.txt"), folder));
		assertNull(PackFolder.add(Files.writeString(elsewhere.resolve("Broken.zip"), "no zip"), folder));
		assertNull(PackFolder.add(Files.writeString(elsewhere.resolve("notes.txt"), "shaders/"), folder));
		try (var files = Files.list(folder)) {
			assertEquals(0, files.count());
		}
	}

	@Test
	void neverOverwritesAPack() throws IOException {
		Files.writeString(folder.resolve("Pack.zip"), "the one that was here");
		assertEquals("Pack 2.zip", PackFolder.add(zip("Pack.zip", "shaders/final.fsh"), folder));
		assertEquals("the one that was here", Files.readString(folder.resolve("Pack.zip")));
	}

	@Test
	void copiesFolders() throws IOException {
		var pack = elsewhere.resolve("Open");
		Files.createDirectories(pack.resolve("shaders/lang"));
		Files.writeString(pack.resolve("shaders/lang/en_us.lang"), "a=b");
		assertEquals("Open", PackFolder.add(pack, folder));
		assertEquals("a=b", Files.readString(folder.resolve("Open/shaders/lang/en_us.lang")));
		assertEquals("Open", PackFolder.add(folder.resolve("Open"), folder));
	}
}
