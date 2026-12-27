package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ShaderTextsTest {
	/** Each version of Minecraft gets its own choice of them. */
	@Test
	void everythingThatIsIncludedIsThere() throws Exception {
		var all = Path.of(ShaderTexts.class.getResource("/assets/damascium/shaders/given.glsl").toURI()).getParent();
		try (var files = Files.list(all)) {
			var names = files.filter(Files::isRegularFile).map(file -> file.getFileName().toString()).toList();
			assertTrue(names.size() > 10, names.toString());
			names.forEach(name -> assertFalse(ShaderTexts.whole(name).contains("#include"), name));
		}
	}
}
