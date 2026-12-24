package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackSourceTest {
	@TempDir
	Path folder;

	private Path zip(String... names) throws IOException {
		var file = folder.resolve("pack.zip");
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			for (var name : names) {
				zip.putNextEntry(new ZipEntry(name));
				zip.write(name.getBytes(StandardCharsets.UTF_8));
			}
		}
		return file;
	}

	@Test
	void readsAZip() throws IOException {
		try (var pack = PackSource.open(zip("License.txt", "shaders/a.fsh", "shaders/world0/b.fsh", "shaders/world0/c.fsh"))) {
			assertEquals(List.of("a.fsh", "world0"), pack.list("/"));
			assertEquals(List.of("b.fsh", "c.fsh"), pack.list("/world0"));
			assertEquals(List.of(), pack.list("/world1"));
			assertArrayEquals("shaders/world0/b.fsh".getBytes(StandardCharsets.UTF_8), pack.read("/world0/b.fsh"));
			assertFalse(pack.isFile("/world0"));
			assertFalse(pack.isFile("/License.txt"));
			assertThrows(IOException.class, () -> pack.read("/nothing"));
		}
	}

	@Test
	void looksThroughAFolderAroundThePack() throws IOException {
		try (var pack = PackSource.open(zip("My Pack/shaders/a.fsh", "My Pack/shaders/lib/shaders/b.glsl"))) {
			assertTrue(pack.isFile("/a.fsh"));
			assertTrue(pack.isFile("/lib/shaders/b.glsl"));
		}
	}

	@Test
	void namesInAZipCannotLeaveIt() throws IOException {
		try (var pack = PackSource
				.open(zip("shaders/a.fsh", "../../etc/passwd", "shaders/../../../b.fsh", "/shaders/c.fsh", "shaders\\d.fsh"))) {
			assertEquals(List.of("a.fsh", "c.fsh", "d.fsh"), pack.list("/"));
		}
	}

	@Test
	void withoutShadersItIsNoPack() throws IOException {
		var file = zip("a.fsh");
		assertThrows(IOException.class, () -> PackSource.open(file));
	}

	@Test
	void zipBombsAreRefused() throws IOException {
		var file = folder.resolve("bomb.zip");
		try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
			zip.putNextEntry(new ZipEntry("shaders/a.fsh"));
			var zeros = new byte[1 << 20];
			for (int i = 0; i < 65; i++) {
				zip.write(zeros);
			}
		}
		try (var pack = PackSource.open(file)) {
			assertThrows(IOException.class, () -> pack.read("/a.fsh"));
		}
	}

	@Test
	void linksInAFolderCannotLeaveIt() throws IOException {
		var shaders = Files.createDirectories(folder.resolve("pack/shaders/lib"));
		Files.writeString(folder.resolve("secret"), "secret");
		Files.writeString(shaders.resolve("a.glsl"), "a");
		Files.createSymbolicLink(shaders.resolve("b.glsl"), folder.resolve("secret"));
		Files.createSymbolicLink(shaders.resolve("c"), folder);
		try (var pack = PackSource.open(folder.resolve("pack"))) {
			assertTrue(pack.isFile("/lib/a.glsl"));
			assertFalse(pack.isFile("/lib/b.glsl"));
			assertFalse(pack.isFile("/lib/c/secret"));
			assertThrows(IOException.class, () -> pack.read("/lib/b.glsl"));
			assertThrows(IOException.class, () -> pack.read("/../../secret"));
		}
	}
}
