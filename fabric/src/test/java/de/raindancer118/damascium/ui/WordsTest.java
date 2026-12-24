package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class WordsTest {
	private static java.util.Set<String> keys(String language) throws IOException {
		try (var reader = new InputStreamReader(WordsTest.class.getResourceAsStream("/assets/damascium/lang/" + language + ".json"),
				StandardCharsets.UTF_8)) {
			return new TreeSet<>(JsonParser.parseReader(reader).getAsJsonObject().keySet());
		}
	}

	@Test
	void everyTextIsTranslated() throws IOException {
		assertEquals(keys("en_us"), keys("de_de"));
	}

	@Test
	void everyTextTheScreensAskForExists() throws IOException {
		var known = keys("en_us");
		var asked = Pattern.compile("Words\\.of\\(\"([a-zA-Z.]+)\"|(?:Option\\.(?:range|toggle|pick)|[^.\\w](own))\\(\"([a-zA-Z]+)\"");
		try (var files = Files.walk(Path.of("src/main/java/de/raindancer118/damascium/ui"))) {
			for (var file : files.filter(Files::isRegularFile).toList()) {
				var match = asked.matcher(Files.readString(file));
				while (match.find()) {
					if (match.group(1) != null) {
						assertTrue(match.group(1).endsWith(".") || known.contains(match.group(1)), file + " asks for " + match.group(1));
					} else if (match.group(2) != null) {
						assertTrue(known.contains("option." + match.group(3)), file + " asks for a name of " + match.group(3));
					}
				}
			}
		}
	}

	@Test
	void theScreensStayCalm() throws IOException {
		for (var language : new String[] {"en_us", "de_de"}) {
			var text = new String(getClass().getResourceAsStream("/assets/damascium/lang/" + language + ".json").readAllBytes(),
					StandardCharsets.UTF_8);
			assertFalse(text.contains("!"), language);
		}
	}

	@Test
	void optionsOfMinecraftLookLikeOurs() {
		assertEquals("Max framerate", Words.calm("Max Framerate", "en_us"));
		assertEquals("GUI scale", Words.calm("GUI Scale", "en_gb"));
		assertEquals("Use VSync", Words.calm("Use VSync", "en_us"));
		assertEquals("Weiches Licht", Words.calm("Weiches Licht", "de_de"));
	}

	@Test
	void namesThatGiveAwayTheServerAreNoticed() {
		for (var name : new String[] {"play.example.net", "Survival on play.example.net", "EXAMPLE.NET:25566", "192.0.2.7",
			"mine 2001:db8::7", "localhost"}) {
			assertTrue(Words.tellsAddress(name, name.equals("localhost") ? "localhost:25565" : "hidden.example.org"), name);
		}
		for (var name : new String[] {"Autumn SMP", "Survival 1.21.1", "Minecraft Server", "St. Pauli", "Build 12:30"}) {
			assertFalse(Words.tellsAddress(name, "play.example.net:25565"), name);
		}
	}

	@Test
	void labelsLoseTheDotsOfMinecraft() {
		assertEquals("Options", Words.label("Options..."));
		assertEquals("Optionen", Words.label("Optionen …"));
		assertEquals("Mods (3)", Words.label("Mods (3)"));
	}
}
