package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import de.raindancer118.damascium.Settings;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The pages need a running game, so this reads what they are made of. */
class PagesTest {
	private static final Path UI = Path.of("src/main/java/de/raindancer118/damascium/ui");
	/** Newer versions of Minecraft have pages of their own, but the same names. */
	private static final Path NEWER_UI = Path.of("../fabric-26").resolve(UI);

	/** Whoever finds a setting on two pages wonders which one counts. */
	@Test
	void everyOptionIsOnOnePage() throws IOException {
		var seen = new HashSet<String>();
		var option = Pattern.compile("(?:own|action|likeGraphics|Option\\.\\w+|About\\.of)\\(\"([a-zA-Z]+)\"");
		var pages = Files.readString(UI.resolve("Pages.java")) + Files.readString(UI.resolve("LandPages.java"));
		for (var match : option.matcher(pages).results().toList()) {
			assertTrue(seen.add(match.group(1)), match.group(1));
		}
		assertTrue(seen.size() > 90, "only " + seen.size());
	}

	/** They change the picture, so there has to be a way to them. */
	@Test
	void everySettingOfDistantLandHasAnOption() throws IOException {
		var page = Files.readString(UI.resolve("LandPages.java"));
		// This one only belongs to servers
		var missing = Stream.of(Settings.class.getFields()).map(Field::getName)
				.filter(name -> name.matches("horizon.*|.*Horizon|.*Border") && !name.equals("sendsHorizon"))
				.filter(name -> !page.contains("settings." + name)).toList();
		assertEquals(java.util.List.of(), missing);
	}

	@Test
	void everyOptionWithANameIsOnAPage() throws IOException {
		String code;
		try (var ours = Files.list(UI); var newer = Files.list(NEWER_UI)) {
			code = Stream.concat(ours, newer).filter(Files::isRegularFile).map(PagesTest::read).collect(Collectors.joining());
		}
		var words = JsonParser.parseString(read(Path.of("src/main/resources/assets/damascium/lang/en_us.json"))).getAsJsonObject();
		var missing = words.keySet().stream().filter(key -> key.startsWith("option."))
				.filter(key -> !code.contains('"' + key + '"') && !code.contains('"' + key.substring("option.".length()) + '"')).toList();
		assertEquals(java.util.List.of(), missing);
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException broken) {
			throw new java.io.UncheckedIOException(broken);
		}
	}
}
