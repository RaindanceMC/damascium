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
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class WordsTest {
	private static Set<String> keys(String language) throws IOException {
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
		var text = Pattern.compile("Words\\.of\\(\"([a-zA-Z.]+)\"|\"(value\\.[a-zA-Z]+)\"");
		var option = Pattern.compile("[^.\\w](?:own|action)\\(\"([a-zA-Z]+)\"");
		try (var files = Files.walk(Path.of("src/main/java/de/raindancer118/damascium/ui"))) {
			for (var file : files.filter(Files::isRegularFile).toList()) {
				var code = Files.readString(file);
				for (var match : text.matcher(code).results().toList()) {
					var key = match.group(1) != null ? match.group(1) : match.group(2);
					assertTrue(key.endsWith(".") || known.contains(key), file + " asks for " + key);
				}
				for (var match : option.matcher(code).results().toList()) {
					assertTrue(known.contains("option." + match.group(1)), file + " asks for a name of " + match.group(1));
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
		assertEquals("Max framerate", Words.sentenceCase("Max Framerate", "en_us"));
		assertEquals("GUI scale", Words.sentenceCase("GUI Scale", "en_gb"));
		assertEquals("Use VSync", Words.sentenceCase("Use VSync", "en_us"));
		assertEquals("Weiches Licht", Words.sentenceCase("Weiches Licht", "de_de"));
	}

	@Test
	void namesThatGiveAwayTheServerAreNoticed() {
		for (var name : new String[] {"play.example.net", "Survival on play.example.net", "EXAMPLE.NET:25566", "192.0.2.7",
			"mine 2001:db8::7", "localhost"}) {
			assertTrue(Words.containsAddress(name, name.equals("localhost") ? "localhost:25565" : "hidden.example.org"), name);
		}
		for (var name : new String[] {"Autumn SMP", "Survival 1.21.1", "Minecraft Server", "St. Pauli", "Build 12:30"}) {
			assertFalse(Words.containsAddress(name, "play.example.net:25565"), name);
		}
	}

	@Test
	void labelsLoseTheDotsOfMinecraft() {
		assertEquals("Options", Words.withoutDots("Options..."));
		assertEquals("Optionen", Words.withoutDots("Optionen …"));
		assertEquals("Mods (3)", Words.withoutDots("Mods (3)"));
	}
}
