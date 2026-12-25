package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shader pack that comes with the mod. */
class OwnPackTest {
	private static final Path PACK = Path.of("src/main/resources/damascium/shaderpack");
	private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

	private static ShaderPack open(Map<String, String> saved, boolean hasFarTerrain) throws IOException {
		return ShaderPack.open(PACK, saved, RealPackTest.macros(hasFarTerrain), EnumSet.allOf(Feature.class));
	}

	/** Everything that the pack draws with these options, checked by a compiler. */
	private static List<String> failures(Path folder, Map<String, String> saved, boolean hasFarTerrain) throws Exception {
		var failures = new ArrayList<String>();
		var checked = new HashSet<Map<Stage, String>>();
		var formats = List.of(Inputs.game(EnumSet.allOf(Inputs.Attribute.class)), Inputs.game(Set.of()), Inputs.lines(),
				RealPackTest.pulled());
		try (var pack = open(saved, hasFarTerrain)) {
			assertEquals(List.of(), pack.warnings());
			for (var dimension : DIMENSIONS) {
				for (var format : formats) {
					for (var entry : RealPackTest.translate(pack.dimension(dimension), format, hasFarTerrain).entrySet()) {
						String error = checked.add(entry.getValue().sources) ? Glslang.check(folder, entry.getValue()) : null;
						if (error != null) {
							failures.add(dimension + " " + entry.getKey() + " " + saved + ": " + error);
						}
					}
				}
			}
		}
		assertTrue(checked.size() > 20, checked.size() + " programs");
		return failures;
	}

	/** Shaders also switch parts of each other, but whatever players may choose stands in this file. */
	private static Set<String> forPlayers() throws IOException {
		var options = new TreeSet<String>();
		for (var line : Files.readAllLines(PACK.resolve("shaders/lib/options.glsl"))) {
			if (line.startsWith("#define ")) {
				options.add(line.split(" ")[1]);
			}
		}
		return options;
	}

	@Test
	void everyProfileIsValid(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var profiles = new ArrayList<Map<String, String>>();
		try (var pack = open(Map.of(), true)) {
			assertTrue(pack.profiles().current(pack.options()) != null, "what it starts with is none of the profiles");
			pack.profiles().all().forEach(profile -> profiles.add(profile.values()));
		}
		for (var profile : profiles) {
			assertEquals(List.of(), failures(folder, profile, true));
			assertEquals(List.of(), failures(folder, profile, false));
		}
	}

	@Test
	void randomOptionsAreValid(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var random = new Random(1);
		for (int i = 0; i < 6; i++) {
			var saved = new HashMap<String, String>();
			try (var pack = open(Map.of(), true)) {
				forPlayers().stream().map(pack.options()::get).filter(option -> random.nextBoolean())
						.forEach(option -> saved.put(option.name(), option.values().get(random.nextInt(option.values().size()))));
			}
			assertEquals(List.of(), failures(folder, saved, i % 2 == 0));
		}
	}

	/** An option that nobody can find is of no use, and one without a name looks like a mistake. */
	@Test
	void everyOptionHasAPlaceAndANameInBothLanguages() throws IOException {
		try (var pack = open(Map.of(), true)) {
			var shown = new ArrayList<String>();
			var texts = new TreeSet<>(Set.of("profile", "profile.comment"));
			pack.menu().screens.forEach((screen, content) -> {
				if (!screen.isEmpty()) {
					texts.add("screen." + screen);
				}
				content.entries().stream().filter(entry -> entry.kind() == Menu.Kind.OPTION).forEach(entry -> shown.add(entry.name()));
			});
			pack.profiles().all().forEach(profile -> texts.add("profile." + profile.name()));
			var hidden = forPlayers();
			shown.forEach(hidden::remove);
			assertEquals(Set.of(), hidden);
			shown.forEach(option -> texts.addAll(List.of("option." + option, "option." + option + ".comment")));
			for (var language : List.of("en_us", "de_de")) {
				var words = pack.language(language);
				var missing = new TreeSet<>(texts);
				missing.removeAll(words.keySet());
				assertEquals(Set.of(), missing, language);
				words.forEach((key, text) -> assertFalse(text.contains("!"), key));
			}
			assertEquals(new TreeSet<>(pack.language("en_us").keySet()), new TreeSet<>(pack.language("de_de").keySet()));
		}
	}
}
