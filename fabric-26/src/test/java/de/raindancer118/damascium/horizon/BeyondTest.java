package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Each version of Minecraft has mixins of its own for the passes, and one of them has to ask for what lies beyond the chunks. */
class BeyondTest {
	private static final String MIXINS = "/de/raindancer118/damascium/mixin/";

	@Test
	void someMixinAsksForIt() throws IOException {
		boolean isAsked = false;
		try (var file = new InputStreamReader(BeyondTest.class.getResourceAsStream("/damascium.mixins.json"), StandardCharsets.UTF_8)) {
			for (var name : JsonParser.parseReader(file).getAsJsonObject().getAsJsonArray("client")) {
				try (var type = BeyondTest.class.getResourceAsStream(MIXINS + name.getAsString().replace('.', '/') + ".class")) {
					isAsked |= type != null && new String(type.readAllBytes(), StandardCharsets.ISO_8859_1).contains("beyond");
				}
			}
		}
		assertTrue(isAsked);
	}
}
