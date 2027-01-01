package de.raindancer118.damascium.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.horizon.HiddenPlaces;
import de.raindancer118.damascium.horizon.HiddenPlaces.Place;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {
	private static Settings read(String text) throws InvalidConfigurationException {
		var file = new YamlConfiguration();
		file.loadFromString(text);
		return Settings.of(file);
	}

	@Test
	void theFileThatComesWithItIsTheDefault() throws Exception {
		try (var from = new InputStreamReader(Objects.requireNonNull(Settings.class.getResourceAsStream("/config.yml")),
				StandardCharsets.UTF_8)) {
			assertEquals(read(""), Settings.of(YamlConfiguration.loadConfiguration(from)));
		}
		assertEquals(1024 * 16, read("").reach("world", "minecraft:overworld"));
	}

	@Test
	void worldsHaveTheirOwnDistance() throws Exception {
		var settings = read("distance: 100\nworlds:\n  mining: 0\n  'minecraft:the_end': 64\n");
		assertEquals(1600, settings.reach("world", "minecraft:overworld"));
		assertEquals(0, settings.reach("mining", "minecraft:mining"));
		assertEquals(1024, settings.reach("world_the_end", "minecraft:the_end"));
	}

	@Test
	void nonsenseDoesNoHarm() throws Exception {
		var settings = read("distance: -5\nkilobytes-per-second: -1\nworlds: [a, b]\n");
		assertEquals(0, settings.reach("world", "minecraft:overworld"));
		assertEquals(0, settings.bytesPerSecond());
		assertEquals(Settings.FARTHEST * 16, read("distance: 99999999").reach("world", "minecraft:overworld"));
	}

	@Test
	void hiddenPlacesComeBack(@TempDir Path folder) throws IOException {
		var file = folder.resolve("hidden.yml");
		var places = new HiddenFile(file);
		assertEquals(HiddenPlaces.NONE, places.of("minecraft:overworld"));
		places.add("minecraft:overworld", new Place("base", -100, 2000, 64));
		places.add("minecraft:overworld", new Place("Vault.2", 5, 6, 7));
		places.add("minecraft:the_end", new Place("base", 1, 2, 3));
		places.add("minecraft:overworld", new Place("base", -101, 2000, 65));
		var again = new HiddenFile(file);
		assertEquals(List.of(new Place("Vault.2", 5, 6, 7), new Place("base", -101, 2000, 65)),
				again.of("minecraft:overworld").places().stream().sorted((a, b) -> a.name().compareTo(b.name())).toList());
		assertTrue(again.remove("minecraft:overworld", "base"));
		assertEquals(1, new HiddenFile(file).of("minecraft:overworld").places().size());
		assertEquals(1, new HiddenFile(file).of("minecraft:the_end").places().size());
	}

	/** Who cannot read what is hidden must not go on as if nothing was. */
	@Test
	void aBrokenListIsAnError(@TempDir Path folder) throws IOException {
		var file = folder.resolve("hidden.yml");
		for (var text : List.of("a: [", "'minecraft:overworld':\n- {name: base, x: 1}\n", "'minecraft:overworld': 5\n")) {
			Files.writeString(file, text);
			org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> new HiddenFile(file), text);
		}
	}
}
