package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.raindancer118.damascium.shaders.Glslang;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TerrainShaderTest {
	/** What OpenGL promises for the size of a work group. */
	private static final int MOST_TOGETHER = 1024;

	private static String text(String file, String... defines) {
		return "#version " + (List.of(defines).contains("OLD") ? 330 : 430) + " core\n" + ShaderTexts.whole(file, defines);
	}

	@ParameterizedTest
	@ValueSource(
			strings = {"SINGLE,OPAQUE", "FLOWERS,ALPHA_TEST 0.5", "FLOWERS,ALPHA_TEST 0.1", "LISTED,SINGLE,OPAQUE",
				"LISTED,CHANGED,FLOWERS,ALPHA_TEST 0.5", "WATER", "CLEAR,SINGLE,OPAQUE", "LISTED,CHANGED,CLEAR,FLOWERS,ALPHA_TEST 0.5",
				"OLD,TEXELS,CLEAR,FLOWERS,ALPHA_TEST 0.1", "WATER,HULLS", "PAGES 4,PAGE 134213632u,LISTED,SINGLE,OPAQUE",
				"PAGES 8,PAGE 134213632u,LISTED,CHANGED,FLOWERS,ALPHA_TEST 0.5", "PAGES 8,PAGE 134213632u,WATER,HULLS",
				"OLD,TEXELS,SINGLE,OPAQUE", "OLD,TEXELS,FLOWERS,ALPHA_TEST 0.1", "OLD,TEXELS,WATER", "OLD,TEXELS,WATER,HULLS",
				"TEXELS,FLOWERS,ALPHA_TEST 0.5", "TEXELS,LISTED,CHANGED,FLOWERS,ALPHA_TEST 0.1", "TEXELS,WATER,HULLS",
				"SINGLE,OPAQUE,AIR", "LISTED,CHANGED,SINGLE,OPAQUE,AIR,CLOUDED,LAMPS", "LISTED,CLEAR,SINGLE,OPAQUE,AIR,CLOUDED",
				"LISTED,CHANGED,CLEAR,FLOWERS,ALPHA_TEST 0.5,AIR,CLOUDED,SWAY,LAMPS", "FLOWERS,ALPHA_TEST 0.1,SWAY",
				"PAGES 8,PAGE 134213632u,LISTED,FLOWERS,ALPHA_TEST 0.5,SWAY", "WATER,AIR,CLOUDED,MIRROR,LAMPS", "WATER,HULLS,AIR,MIRROR",
				"OLD,TEXELS,FLOWERS,ALPHA_TEST 0.1,AIR,CLOUDED,SWAY,LAMPS", "OLD,TEXELS,WATER,AIR,CLOUDED,MIRROR,LAMPS",
				"OLD,TEXELS,CLEAR,SINGLE,OPAQUE,AIR"})
	void everyVariantCompiles(String defines, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		var names = defines.split(",");
		assertNull(Glslang.check(folder, Map.of("vert", text("terrain.vsh", names), "frag", text("terrain.fsh", names))));
	}

	/** A shader pack needs others than the game without one, so a mistake in them stays unseen until somebody chooses a pack. */
	@ParameterizedTest
	@ValueSource(
			strings = {"pyramid", "pyramid,CONTINUED", "cull,OPAQUE", "cull,BLENDED", "cull,OPAQUE,LOOSE", "cull,BLENDED,LOOSE",
				"cull,SHADOW,COUNTED", "cull,SHADOW,UNCOUNTED", "pick", "pick,LOOSE", "tally", "far,LOOSE",
				"pick,LOOSE,FAR", "moving", "ringcheck"})
	void everyStepOfAFrameCompiles(String program, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		var names = program.split(",");
		var text = text(names[0] + ".csh", Arrays.copyOfRange(names, 1, names.length));
		assertNull(Glslang.check(folder, Map.of("comp", text)));
		// glslang lets it pass, NVIDIA does not
		int together = Pattern.compile("local_size_[xyz] = (\\d+)").matcher(text).results()
				.mapToInt(size -> Integer.parseInt(size.group(1))).reduce(1, Math::multiplyExact);
		assertTrue(together <= MOST_TOGETHER, together + " at once");
	}

	@ParameterizedTest
	@ValueSource(strings = {"NEW", "OLD"})
	void cloudsCompile(String define, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		assertNull(Glslang.check(folder, Map.of("vert", text("clouds.vsh", define), "frag", text("clouds.fsh", define))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"NEW", "OLD"})
	void rainCompiles(String define, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		assertNull(Glslang.check(folder, Map.of("vert", text("rain.vsh", define), "frag", text("rain.fsh", define))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"gather", "shrink", "spread", "grade", "night", "recolor", "enlarge"})
	void everythingThatFillsAPictureCompiles(String name, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		assertNull(Glslang.check(folder, Map.of("vert", text("box.vsh", "OLD"), "frag", text(name + ".fsh", "OLD"))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"seam,BEGIN", "seam,JOIN", "seam,END", "edge,RAISE", "edge,CLEAR", "edge,CLEAR,BEHIND"})
	void whatChangesTheDepthCompiles(String part, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		String name = part.substring(0, part.indexOf(','));
		var defines = part.substring(name.length() + 1).split(",");
		assertNull(Glslang.check(folder, Map.of("vert", text(name + ".vsh", defines), "frag", text(name + ".fsh", defines))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"NEW", "OLD"})
	void theSkyCompiles(String define, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		assertNull(Glslang.check(folder, Map.of("vert", text("overhead.vsh", define), "frag", text("overhead.fsh", define))));
	}

	@ParameterizedTest
	@ValueSource(
			strings = {"DAMASCIUM_LISTED", "DAMASCIUM_LISTED,AIR", "DAMASCIUM_LISTED,AIR,CLOUDED", "DAMASCIUM_LISTED,PLANTS",
				"DAMASCIUM_LISTED,PLANTS,AIR,CLOUDED", "CLEAR", "CLEAR,AIR,CLOUDED,MIRROR",
				"CLEAR,AIR,MIRROR"})
	void farTerrainCompiles(String defines, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		var names = defines.split(",");
		assertNull(Glslang.check(folder, Map.of("vert", text("distant.vsh", names), "frag", text("distant.fsh", names))));
	}

	/** glslang lets it pass, drivers do not. */
	@Test
	void oldCardsHearOfInvariantValuesOnBothSides(@TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		for (var defines : new String[][] {{"OLD", "TEXELS", "WATER"}, {"OLD", "TEXELS", "CLEAR", "SINGLE", "OPAQUE"}}) {
			var out = invariant("out", Glslang.preprocess(folder, "vert", text("terrain.vsh", defines)));
			assertEquals(List.of(defines).contains("CLEAR") ? 2 : 3, out.size());
			assertEquals(out, invariant("in", Glslang.preprocess(folder, "frag", text("terrain.fsh", defines))));
		}
	}

	private static Set<String> invariant(String side, String text) {
		return Pattern.compile("invariant\\s+" + side + "\\s+(\\w+\\s+\\w+)").matcher(text).results().map(found -> found.group(1))
				.collect(Collectors.toSet());
	}

	/** The card may only test and write the depth before the shader runs where nothing is thrown away. */
	@ParameterizedTest
	@ValueSource(strings = {"OPAQUE", "ALPHA_TEST 0.5", "WATER", "WATER,HULLS"})
	void testsTheDepthEarlyWhereNothingIsThrownAway(String defines, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.isExecutable(Glslang.PATH));
		var plain = Glslang.preprocess(folder, "frag", text("terrain.fsh", defines.split(",")));
		assertEquals(!plain.contains("discard"), plain.contains("early_fragment_tests"));
	}
}
