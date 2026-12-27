package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** What the loader reads. It is written twice, once for 1.21.1 and once for everything newer. */
class ModFileTest {
	private static JsonObject modFile(String project) throws IOException {
		return JsonParser.parseString(Files.readString(Path.of("..", project, "src/main/resources/fabric.mod.json"))).getAsJsonObject();
	}

	/** Two mods that both draw the terrain would show it twice, or not at all. */
	@Test
	void refusesWhatTheOldOneRefuses() throws IOException {
		var refused = modFile("fabric-26").getAsJsonObject("breaks").keySet();
		assertTrue(refused.containsAll(modFile("fabric").getAsJsonObject("breaks").keySet()), refused::toString);
	}

	@Test
	void linksToTheSamePlaces() throws IOException {
		for (var part : new String[] {"id", "name", "contact", "license", "authors"}) {
			assertEquals(modFile("fabric").get(part), modFile("fabric-26").get(part), part);
		}
	}
}
