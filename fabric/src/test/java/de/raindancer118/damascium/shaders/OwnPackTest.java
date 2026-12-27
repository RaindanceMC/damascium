package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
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
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shader pack that comes with the mod. */
public class OwnPackTest {
	private static final Path PACK = pack();
	private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

	private static final Set<ProgramId> BEFORE_THE_LIGHT = EnumSet.of(ProgramId.BASIC, ProgramId.LINE, ProgramId.TERRAIN,
			ProgramId.TERRAIN_SOLID,
			ProgramId.TERRAIN_CUTOUT, ProgramId.BLOCK, ProgramId.BLOCK_TRANSLUCENT, ProgramId.BEACON_BEAM,
			ProgramId.ENTITIES, ProgramId.ENTITIES_TRANSLUCENT, ProgramId.TEXT, ProgramId.TEXT_SEE_THROUGH, ProgramId.LIGHTNING,
			ProgramId.ENTITIES_GLOWING, ProgramId.SPIDER_EYES,
			ProgramId.HAND, ProgramId.DH_TERRAIN);

	/** Most programs do not care about most options, and once is enough. */
	private static final Set<Map<Stage, String>> CHECKED = new HashSet<>();

	private static Path pack() {
		try {
			return Path.of(OwnPackTest.class.getResource("/damascium/shaderpack/shaders/shaders.properties").toURI()).getParent().getParent();
		} catch (URISyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	public static ShaderPack open(Map<String, String> saved, boolean hasFarTerrain) throws IOException {
		return open(saved, hasFarTerrain, true);
	}

	/** @param isOurs whether it runs in this mod, others do not help it */
	private static ShaderPack open(Map<String, String> saved, boolean hasFarTerrain, boolean isOurs) throws IOException {
		var macros = RealPackTest.macros(hasFarTerrain);
		if (!isOurs) {
			macros.remove("IS_DAMASCIUM");
		}
		return ShaderPack.open(PACK, saved, macros, EnumSet.allOf(Feature.class));
	}

	/** Everything that the pack draws with these options, checked by a compiler. */
	private static List<String> failures(Path folder, Map<String, String> saved, boolean hasFarTerrain, boolean isOurs) throws Exception {
		var programs = new HashMap<Map<Stage, String>, String>();
		var shaders = new ArrayList<Shader>();
		var formats = List.of(Inputs.game(EnumSet.allOf(Inputs.Attribute.class)), Inputs.game(Set.of()), Inputs.lines(),
				RealPackTest.pulled());
		try (var pack = open(saved, hasFarTerrain, isOurs)) {
			assertEquals(List.of(), pack.warnings());
			for (var dimension : DIMENSIONS) {
				for (var format : formats) {
					for (var entry : RealPackTest.translate(pack.dimension(dimension), format, hasFarTerrain).entrySet()) {
						var shader = entry.getValue();
						programs.putIfAbsent(shader.sources, dimension + " " + entry.getKey());
						if (CHECKED.add(shader.sources)) {
							shaders.add(shader);
						}
					}
				}
			}
		}
		assertTrue(programs.size() > 20, programs.size() + " programs");
		try (var workers = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())) {
			var checks = new ArrayList<Callable<String>>();
			for (var shader : shaders) {
				checks.add(() -> {
					var own = Files.createTempDirectory(folder, "program");
					String error = Glslang.check(own, shader);
					return error == null ? null : programs.get(shader.sources) + " " + saved + ": " + error;
				});
			}
			var failures = new ArrayList<String>();
			for (var check : workers.invokeAll(checks)) {
				if (check.get() != null) {
					failures.add(check.get());
				}
			}
			return failures;
		}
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

	/** The options of each. */
	public static List<Map<String, String>> profiles() throws IOException {
		var profiles = new ArrayList<Map<String, String>>();
		try (var pack = open(Map.of(), true)) {
			assertTrue(pack.profiles().current(pack.options()) != null, "what it starts with is none of the profiles");
			pack.profiles().all().forEach(profile -> profiles.add(profile.values()));
		}
		return profiles;
	}

	@Test
	void everyProfileIsValid(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		for (var profile : profiles()) {
			assertEquals(List.of(), failures(folder, profile, true, true));
			assertEquals(List.of(), failures(folder, profile, false, false));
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
			assertEquals(List.of(), failures(folder, saved, i % 2 == 0, i % 3 > 0));
		}
	}

	/** While a page of settings is open, its numbers are uniforms. Only a few have to stay constants. */
	@Test
	void slidersFollowAtOnce(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var numbers = new TreeSet<String>();
		var live = new TreeSet<String>();
		try (var pack = ShaderPack.open(PACK, Map.of(), RealPackTest.macros(true), EnumSet.allOf(Feature.class), forPlayers(), false)) {
			forPlayers().stream().map(pack.options()::get)
					.filter(option -> !option.toggle() && !option.constant() && option.values().size() > 5).map(Option::name)
					.forEach(numbers::add);
			for (var dimension : DIMENSIONS) {
				for (var entry : RealPackTest.translate(pack.dimension(dimension), RealPackTest.pulled(), true).entrySet()) {
					assertNull(Glslang.check(folder, entry.getValue()), entry.getKey());
				}
				pack.live().names().forEach(name -> live.add(name.substring(LiveOptions.PREFIX.length())));
			}
		}
		numbers.removeAll(live);
		// These also decide which programs there are, or how large something is
		assertEquals(Set.of("BLOOM", "LIGHT_FOG", "LIGHT_REACH", "RAY_LIGHT"), numbers);
	}

	/** The first picture is made of what lies in the buffers 0 and 1, and whatever draws elsewhere before that is lost. */
	@Test
	void everythingBeforeTheLightIsLit() throws IOException {
		try (var pack = open(Map.of(), true)) {
			for (var dimension : DIMENSIONS) {
				for (var id : BEFORE_THE_LIGHT) {
					assertArrayEquals(new int[] {0, 1}, pack.dimension(dimension).program(id).drawBuffers, dimension + " " + id);
				}
				for (var id : List.of(ProgramId.ARMOR_GLINT, ProgramId.DAMAGED_BLOCK)) {
					assertArrayEquals(new int[] {0}, pack.dimension(dimension).program(id).drawBuffers,
							id + " only changes the color of something");
				}
			}
		}
	}

	/**
	 * Drivers do hand over broken numbers now and then. In what a program makes of its own last picture they would stay for good, and
	 * blending keeps them even where it counts the old color as nothing.
	 */
	@Test
	void brokenNumbersDoNotStay() throws IOException {
		int found = 0;
		try (var pack = open(Map.of(), true)) {
			for (var dimension : DIMENSIONS) {
				for (var pass : List.of(Pass.PREPARE, Pass.DEFERRED, Pass.COMPOSITE)) {
					for (var step : pack.dimension(dimension).steps(pass)) {
						var program = step.program();
						if (program == null) {
							continue;
						}
						assertTrue(program.blend == null || program.blend.equals(Blend.OFF), program.name + " mixes by blending");
						var source = Files.readString(PACK.resolve("shaders/" + program.name + ".fsh"));
						for (int buffer : program.drawBuffers) {
							for (var line : source.lines().filter(line -> line.matches(".*\\(colortex" + buffer + "\\b.*")).toList()) {
								found++;
								assertTrue(line.contains("sound(") || line.contains("textureSize("), program.name + ": " + line.strip());
							}
						}
					}
				}
			}
		}
		assertTrue(found >= 3 * DIMENSIONS.size(), found + " looks at the last picture");
	}

	/** Capes only get a normal for every corner because this pack says that it blends them. */
	@Test
	void foldsOfCapesAreSoft() throws IOException {
		try (var pack = open(Map.of(), true)) {
			assertTrue(pack.properties().hasSmoothNormals);
			for (var dimension : DIMENSIONS) {
				var shader = pack.dimension(dimension).program(ProgramId.ENTITIES).translate(RealPackTest.pulled(), AlphaTest.OFF);
				var fragment = shader.sources.get(Stage.FRAGMENT);
				assertTrue(fragment.contains("rounded"), dimension);
				assertFalse(fragment.contains("flat in vec3"), dimension);
			}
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
