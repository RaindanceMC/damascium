package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class PackPathTest {
	@Test
	void resolvesLikeAFolder() {
		assertEquals("/lib/a.glsl", PackPath.resolve("/program", "/lib/a.glsl"));
		assertEquals("/program/a.glsl", PackPath.resolve("/program", "a.glsl"));
		assertEquals("/lib/a.glsl", PackPath.resolve("/program", "../lib/./a.glsl"));
		assertEquals("/lib/a.glsl", PackPath.resolve("/", "lib\\a.glsl"));
		assertEquals("/", PackPath.parent("/a.glsl"));
		assertThrows(PackException.class, () -> PackPath.normalize("/a\0b"));
	}

	@Test
	void nothingLeadsOutOfThePack() {
		var random = new Random(3);
		String[] parts = {"..", ".", "", "a", "b", "...", "/", "\\", "..\\", "~", "C:"};
		for (int i = 0; i < 50_000; i++) {
			var path = new StringBuilder();
			for (int k = random.nextInt(9); k > 0; k--) {
				path.append(parts[random.nextInt(parts.length)]).append(random.nextInt(4) == 0 ? "" : "/");
			}
			String result = PackPath.resolve("/x/y", path.toString());
			assertTrue(result.startsWith("/"), result);
			assertFalse(("/" + result + "/").contains("/../"), result);
			assertFalse(result.contains("\\"), result);
			assertEquals(result, PackPath.normalize(result));
		}
	}
}
