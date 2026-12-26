package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiveOptionsTest {
	private static final String WAVES = "#define WAVES 100 // [0 50 100]\n";
	private static final String UNIFORM = LiveOptions.PREFIX + "WAVES";

	@TempDir
	Path folder;

	private void write(String name, String text) throws IOException {
		Files.createDirectories(folder.resolve("shaders"));
		Files.writeString(folder.resolve("shaders/" + name), text);
	}

	private ShaderPack open(Map<String, String> saved) throws IOException {
		return ShaderPack.open(folder, saved, new Macros(Map.of("MC_VERSION", "12101")), Set.of(), Set.of("WAVES", "FOAM"), false);
	}

	/** What the driver gets for the only program. */
	private static String shader(ShaderPack pack) {
		var program = pack.dimension("minecraft:overworld").steps(Pass.COMPOSITE).getFirst().program();
		return program.translate(Inputs.screen(), AlphaTest.OFF).sources.get(Stage.FRAGMENT);
	}

	private void assertFixed(String program) throws IOException {
		write("composite.fsh", WAVES + program);
		try (var pack = open(Map.of())) {
			assertFalse(shader(pack).contains(LiveOptions.PREFIX), program);
			assertTrue(pack.live().names().isEmpty(), program);
			assertFalse(pack.change(Map.of("WAVES", "50")), program);
			assertTrue(pack.change(Map.of("WAVES", "100")), program);
		}
	}

	@Test
	void valuesChangeWhileThePackIsOpen() throws IOException {
		write("composite.fsh", WAVES + "#define HEIGHT (WAVES * 0.01)\nvoid main() { gl_FragColor = vec4(HEIGHT); }\n");
		try (var pack = open(Map.of("WAVES", "50"))) {
			String shader = shader(pack);
			assertTrue(shader.contains("uniform int " + UNIFORM + ";"), shader);
			assertTrue(shader.contains("(" + UNIFORM + " * 0.01)"), shader);
			assertEquals(Set.of(UNIFORM), pack.live().names());
			assertTrue(pack.live().isInteger(UNIFORM));
			assertEquals(50, pack.live().number(UNIFORM));
			assertTrue(pack.change(Map.of("WAVES", "0")));
			assertEquals(0, pack.live().number(UNIFORM));
		}
	}

	/** 1 and 0.5 in one list only make sense as numbers with a fraction. */
	@Test
	void oneFractionMakesAllOfThemFractions() throws IOException {
		write("composite.fsh", "#define WAVES 1 // [0 0.5 1]\nvoid main() { gl_FragColor = vec4(WAVES); }\n");
		try (var pack = open(Map.of())) {
			String shader = shader(pack);
			assertTrue(shader.contains("uniform float " + UNIFORM + ";"), shader);
			assertFalse(pack.live().isInteger(UNIFORM));
			assertTrue(pack.change(Map.of("WAVES", "0.5")));
			assertEquals(0.5F, pack.live().number(UNIFORM));
		}
	}

	/** The program is only right for values that take the same way through its conditions. */
	@Test
	void conditionsHaveToStayTheSame() throws IOException {
		write("composite.fsh",
				WAVES + "void main() {\ngl_FragColor = vec4(1);\n#if WAVES > 0 && defined WAVES\ngl_FragColor.x = WAVES;\n#endif\n}\n");
		try (var pack = open(Map.of())) {
			String shader = shader(pack);
			assertTrue(shader.contains(".x = " + UNIFORM), shader);
			assertTrue(pack.change(Map.of("WAVES", "50")));
			assertFalse(pack.change(Map.of("WAVES", "0")));
			assertEquals(50, pack.live().number(UNIFORM));
		}
	}

	/** Many packs write "const" in front of whatever does not change, and the picture only gets slower without it. */
	@Test
	void constantsBecomeVariables() throws IOException {
		write("composite.fsh", WAVES + """
				const vec3 color = vec3(WAVES, 1, 2) / 100.0;
				const float half_ = color.x * 0.5, two = 2.0;
				const float all[2] = float[2](0.0, half_);
				const float none = 0.0;
				void main() {
					const float inside = all[1] + two;
					gl_FragColor = vec4(color * inside, none);
				}
				""");
		try (var pack = open(Map.of())) {
			String shader = shader(pack);
			assertTrue(shader.contains("\nvec3 color = vec3(" + UNIFORM), shader);
			assertTrue(shader.contains("\nfloat half_ = "), shader);
			assertTrue(shader.contains("\nfloat all[2] = "), shader);
			assertTrue(shader.contains("\nconst float none = "), shader);
			assertTrue(shader.contains(" float inside = ") || shader.contains("\tfloat inside = ") || shader.contains("\nfloat inside = "),
					shader);
			assertTrue(pack.change(Map.of("WAVES", "50")));
		}
	}

	@Test
	void constantsStayWhereOnlyTheyMayStand() throws IOException {
		assertFixed("void main() { float all[WAVES + 1]; all[0] = 1.0; gl_FragColor = vec4(all[0]); }\n");
		assertFixed("void main() { switch (int(gl_FragCoord.x)) { case WAVES: gl_FragColor = vec4(1); } }\n");
		assertFixed(
				"const int size = WAVES;\nconst int more = size + 1;\nvoid main() { float all[more]; all[0] = 1.0; gl_FragColor = vec4(all[0]); }\n");
		assertFixed("const int size = WAVES;\nvoid main() { switch (int(gl_FragCoord.x)) { case size: gl_FragColor = vec4(1); } }\n");
	}

	/** Damascium looks for them by their names, before anything is drawn. */
	@Test
	void settingsOfThePackStayConstant() throws IOException {
		assertFixed("const float sunPathRotation = WAVES;\nvoid main() { gl_FragColor = vec4(1); }\n");
		assertFixed("const float voxelDistance = float(WAVES);\nvoid main() { gl_FragColor = vec4(voxelDistance); }\n");
		assertFixed(
				"const float half_ = WAVES * 0.5;\nconst float eyeBrightnessHalflife = half_;\nvoid main() { gl_FragColor = vec4(half_); }\n");
	}

	/** One of them must not spoil the others. */
	@Test
	void othersStayLive() throws IOException {
		write("composite.fsh", WAVES
				+ "#define FOAM 10 // [10 20]\nconst int height = WAVES;\nvoid main() { float all[height]; all[0] = 1.0; gl_FragColor = vec4(all[0] + FOAM); }\n");
		try (var pack = open(Map.of())) {
			String shader = shader(pack);
			assertTrue(shader.contains("const int height = 100;"), shader);
			assertEquals(Set.of(LiveOptions.PREFIX + "FOAM"), pack.live().names());
		}
	}

	/** Those files are read once and for all. */
	@Test
	void propertiesNeedTheValueRightAway() throws IOException {
		write("shaders.properties", "variable.float.height = WAVES * 0.01\n");
		assertFixed("void main() { gl_FragColor = vec4(WAVES); }\n");
		write("shaders.properties", "#if WAVES > 50\nseparateAo = true\n#endif\n");
		assertFixed("void main() { gl_FragColor = vec4(WAVES); }\n");
		write("shaders.properties", "");
		write("block.properties", "#if WAVES > 50\nblock.7 = stone\n#endif\n");
		assertFixed("void main() { gl_FragColor = vec4(WAVES); }\n");
	}

	@Test
	void menusDoNotNeedTheValue() throws IOException {
		write("composite.fsh", WAVES + "void main() { gl_FragColor = vec4(WAVES); }\n");
		write("shaders.properties", "sliders = WAVES\nscreen = <empty> \\\n WAVES\nprofile.LOW = WAVES=50\n");
		try (var pack = open(Map.of())) {
			shader(pack);
			assertEquals(Set.of(UNIFORM), pack.live().names());
		}
	}

	@Test
	void otherOptionsNeedAnotherPack() throws IOException {
		write("composite.fsh", WAVES + "#define BLOOM 1 // [1 2]\nvoid main() { gl_FragColor = vec4(WAVES * BLOOM); }\n");
		try (var pack = open(Map.of())) {
			shader(pack);
			assertFalse(pack.change(Map.of("WAVES", "50", "BLOOM", "2")));
			assertEquals(100, pack.live().number(UNIFORM));
			assertTrue(pack.change(Map.of("WAVES", "50", "BLOOM", "1")));
		}
	}

	/** Nobody asked for it, so everything is as it always was. */
	@Test
	void nothingIsLiveByItself() throws IOException {
		write("composite.fsh", WAVES + "void main() { gl_FragColor = vec4(WAVES); }\n");
		try (var pack = ShaderPack.open(folder, Map.of(), new Macros(), Set.of())) {
			assertTrue(shader(pack).contains("vec4(100)"));
			assertFalse(pack.change(Map.of("WAVES", "50")));
		}
	}

	@Test
	void aProgramThatEndsTooSoonIsSaidToBeBroken() throws IOException {
		for (var end : new String[] {"const int HALF", "const int HALF[WAVES", "const int HALF[WAVES]"}) {
			write("composite.fsh", WAVES + "void main() { gl_FragColor = vec4(WAVES); }\n" + end);
			try (var pack = open(Map.of())) {
				assertThrows(PackException.class, () -> shader(pack), end);
			}
		}
	}
}
