package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreprocessorTest {
	private final Warnings warnings = new Warnings();
	private final Map<String, String> files = new HashMap<>();
	private final Macros macros = new Macros();

	private Unit unit(String path) {
		if (!files.containsKey(path)) {
			throw new PackException("There is no " + path);
		}
		return Unit.glsl(SourceFile.of(path, files.get(path)), warnings);
	}

	private Preprocessor.Result run(String source) {
		files.put("/main.fsh", source);
		return Preprocessor.glsl(unit("/main.fsh"), this::unit, macros, warnings);
	}

	private String text(String source) {
		return Token.print(run(source).tokens()).trim();
	}

	private String properties(String source) {
		return Preprocessor.properties(Unit.properties(SourceFile.of("/shaders.properties", source), warnings), macros, warnings);
	}

	/** See docs/proof/horizon.md, 8. */
	@Test
	void hazeCanReachFarther() {
		String start = "#define ATM_FOG_DISTANCE 100 //[50 100]\n#define SCALE 100.0 / ATM_FOG_DISTANCE\n";
		assertEquals("float fog = l / (100* damascium_HazeReach);", text(start + "float fog = l / ATM_FOG_DISTANCE;"));
		assertEquals("fog *= 100.0 / (100* damascium_HazeReach);", text(start + "fog *= SCALE;"));
		assertEquals("const float x = 2.0; float y = z * (100* damascium_HazeReach);",
				text(start + "const float x = 2.0; float y = z * ATM_FOG_DISTANCE;"));
	}

	@Test
	void hazeCanStartElsewhere() {
		String start = "#define FOG_DISTANCE 100\n";
		assertEquals(
				"float a = b - 20.0; fog = 1.0 - exp2(-max0(l -(damascium_HazeStart < 0.0 ? 40.0: damascium_HazeStart)) * 0.4 / (100* damascium_HazeReach));",
				text(start + "float a = b - 20.0; fog = 1.0 - exp2(-max0(l - 40.0) * 0.4 / FOG_DISTANCE);"));
		assertEquals("fog = (l - 0.5) / (100* damascium_HazeReach);", text(start + "fog = (l - 0.5) / FOG_DISTANCE;"));
	}

	@Test
	void hazeStaysWhereItHasToBeKnownBefore() {
		String start = "#define FOG_DISTANCE 100\n#define FOG_DISTANCES 3\n";
		assertEquals("const float fog = 1.0 / 100;", text(start + "const float fog = 1.0 / FOG_DISTANCE;"));
		assertEquals("float steps[100];", text(start + "float steps[FOG_DISTANCE];"));
		assertEquals("x * 3", text(start + "x * FOG_DISTANCES"));
		assertEquals("yes", text(start + "#if 200 / FOG_DISTANCE == 2\nyes\n#endif"));
		macros.define("FOG_DISTANCE", "100");
		assertEquals("uniform.float.x = 1 / 100", properties("uniform.float.x = 1 / FOG_DISTANCE").trim());
	}

	@Test
	void takesOneBranchOfACondition() {
		String source = """
				#if A == 1
				one
				#elif A == 2
					#ifdef B
					two and b
					#else
					two
					#endif
				#elif 1
				three
				#else
				four
				#endif
				end""";
		assertEquals("three\nend", text(source));
		macros.define("A", "1");
		assertEquals("one\nend", text(source));
		macros.define("A", "2");
		assertEquals("two\nend", text(source));
		macros.define("B", "");
		assertEquals("two and b\nend", text(source));
	}

	@Test
	void conditionsInsideASwitchedOffBranchAreNotEvaluated() {
		assertEquals("end", text("#ifdef NO\n#if 1 / 0\n#include \"/missing.glsl\"\n#endif\n#error no\n#endif\nend"));
		assertTrue(warnings.all().isEmpty());
	}

	@Test
	void definedWorksInEverySpelling() {
		assertEquals("a b c", text(
				"#define X\n#define HAS defined(X)\n#if defined X && !defined(Y)\na\n#endif\n#if HAS\nb\n#endif\n#undef X\n#if !HAS\nc\n#endif")
				.replace('\n', ' '));
	}

	@Test
	void functionMacros() {
		assertEquals("((1 + 2) * (3))", text("#define MUL(a, b) ((a) * (b))\nMUL(1 + 2, 3)"));
		assertEquals("max(max(a, b), c)", text("#define max3(a, b, c) max(max(a, b), c)\nmax3(a, b, c)"));
		assertEquals("f + f(1, 2)", text("#define f(x) x\nf + f(f)(1, 2)"));
		assertEquals("textureLod(tex, uv, 0)", text("#define SAMPLE READ\n#define READ(t, c) textureLod(t, c, 0)\nSAMPLE(tex, uv)"));
		assertEquals("vec2(1, 2)", text("#define V(a, b) vec2(a, b)\nV(1,\n2)"));
	}

	@Test
	void pasting() {
		assertEquals("colortex5", text("#define TEX(n) colortex ## n\nTEX(5)"));
		assertEquals("a b1", text("#define P(x, y) a x ## y ## 1\nP(, b)"));
		assertEquals("N1", text("#define N 7\n#define J(x) x ## 1\nJ(N)"));
	}

	@Test
	void aMacroDoesNotExpandInItself() {
		assertEquals("foo + 1", text("#define foo foo + 1\nfoo"));
		assertEquals("a a", text("#define a b a\n#define b a\na"));
	}

	@Test
	void neighboursFromMacrosDoNotMelt() {
		assertEquals("- -1", text("#define ONE -1\n-ONE"));
		assertEquals("x=-1", text("#define ONE -1\nx=ONE").replace("= ", "="));
	}

	@Test
	void commentsVanishButDirectivesInThemStay() {
		var hints = new ArrayList<String>();
		var result = run("""
				a // DRAWBUFFERS:1
				/*
				const int colortex0Format = RGB16F;
				  const bool colortex1Clear = false; */ b
				/* DRAWBUFFERS:02 */
				//* c
				/* RENDERTARGETS: 0,3 */ d""");
		result.tokens().stream().filter(token -> token.kind() == Token.HINT).forEach(token -> hints.add(token.text()));
		assertEquals(List.of("DRAWBUFFERS:!", "const int colortex0Format = RGB16F;", "const bool colortex1Clear = false;", "DRAWBUFFERS:02",
				"RENDERTARGETS:0,3"), hints);
		assertEquals("a b d", Token.print(result.tokens()).trim().replaceAll("\\s+", " "));
	}

	@Test
	void aDirectiveBehindACommentStillCounts() {
		assertEquals("yes", text("/* a\n b */ #define X\n#ifdef X // why\nyes\n#endif /* X */"));
	}

	@Test
	void versionAndExtensionsAreCollected() {
		var result = run(
				"#ifdef NO\n#version 430\n#endif\n#version 130 // old\nint x;\n#extension GL_ARB_a : enable\n#extension GL_ARB_a : enable\n__VERSION__");
		assertEquals("130", result.version());
		assertEquals(List.of("GL_ARB_a : enable"), result.extensions());
		assertEquals("int x;\n130", Token.print(result.tokens()).trim());
	}

	@Test
	void aBackslashContinuesALine() {
		assertEquals("1 + 2 + 3", text("#define SUM 1 + \\\n 2 + \\\n 3\nSUM"));
	}

	@Test
	void onlyTheLastBackslashOfALineContinuesIt() {
		assertEquals("a\nb", text("/// --- \\\\\\\r\n\r\na\r\n// \\\\\n\nb"));
	}

	@Test
	void includesAreFoundFromTheirOwnFolder() {
		files.put("/lib/a.glsl", "a1\n#include \"b.glsl\"\n#include \"../c.glsl\"\na2");
		files.put("/lib/b.glsl", "b");
		files.put("/c.glsl", "c\n#include \"/lib/b.glsl\"");
		files.put("/program/main.glsl", "");
		assertEquals("a1 b c b a2", text("#include \"/lib/a.glsl\"").replace('\n', ' '));
		assertEquals("b", text("#include \"/../../lib/b.glsl\" // leaves the pack"));
	}

	@Test
	void aMissingFileIsNamedWithThePlace() {
		var error = assertThrows(PackException.class, () -> text("x\n#include \"/nothing.glsl\""));
		assertEquals("There is no /nothing.glsl, included in /main.fsh:2", error.getMessage());
	}

	@Test
	void circlesAreNamed() {
		files.put("/a.glsl", "#include \"/b.glsl\"");
		files.put("/b.glsl", "#include \"/a.glsl\"");
		var error = assertThrows(PackException.class, () -> text("#include \"/a.glsl\""));
		assertTrue(error.getMessage().endsWith("/main.fsh -> /a.glsl -> /b.glsl -> /a.glsl"), error.getMessage());
	}

	@Test
	void bombsEndInAnError() {
		var macroBomb = new StringBuilder("#define A0 x x\n");
		var includeBomb = new StringBuilder();
		for (int i = 1; i < 60; i++) {
			macroBomb.append("#define A").append(i).append(" A").append(i - 1).append(" A").append(i - 1).append('\n');
			files.put("/i" + i, ("#include \"/i" + (i + 1) + "\"\n").repeat(2));
		}
		files.put("/i60", "");
		includeBomb.append("#include \"/i1\"");
		var argumentBomb = "#define D(x) x x\n" + "D(".repeat(60) + "y" + ")".repeat(60);
		var deep = "#define I(x) x\n" + "I(".repeat(5000) + "y" + ")".repeat(5000);
		var parentheses = "#if " + "(".repeat(100_000) + "\n#endif";
		for (var bomb : List.of(macroBomb + "A59", includeBomb.toString(), argumentBomb, deep, parentheses)) {
			assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertThrows(PackException.class, () -> text(bomb)));
		}
	}

	@Test
	void whatIsBrokenWarnsAndGoesOn() {
		assertEquals("a b c", text("a\n#endif\nb\n#frobnicate\n#define\n#if 1\nc").replace('\n', ' '));
		assertEquals(4, warnings.all().size(), warnings.all().toString());
	}

	@Test
	void propertiesKeepTheirText() {
		macros.define("SIZE", "0.5");
		macros.define("MC_VERSION", "12101");
		assertEquals("""

				texture.noise=lib/textures/cloud-water.png
				size.buffer.colortex1 = 0.5 0.5

				block.10001=minecraft:oak_log:axis=x \\
				tnt

				end=//1
				""", properties("""
				# a comment that isn't one #define
				texture.noise=lib/textures/cloud-water.png
				   size.buffer.colortex1 = SIZE SIZE

				#if MC_VERSION >= 11300
				block.10001=minecraft:oak_log:axis=x \\
				  tnt #
				#endif
				end=//1
				"""));
	}

	/** The compiler of the machine is the judge: random macros and conditions have to come out the same way. */
	@Test
	void agreesWithTheCPreprocessor(@TempDir Path folder) throws IOException, InterruptedException {
		Assumptions.assumeTrue(Files.isExecutable(Path.of("/usr/bin/cpp")));
		var random = new Random(2);
		var sources = new ArrayList<String>();
		var all = new StringBuilder();
		for (int i = 0; i < 300; i++) {
			String source = randomSource(random);
			sources.add(source);
			all.append(source);
			for (int name = 0; name < 12; name++) {
				all.append("#undef M").append(name).append('\n');
			}
			all.append("NEXT\n");
		}
		var input = folder.resolve("input.c");
		var output = folder.resolve("output.c");
		Files.writeString(input, all);
		int exit = new ProcessBuilder("/usr/bin/cpp", "-P", "-w", "-undef", input.toString(), output.toString()).inheritIO().start()
				.waitFor();
		assertEquals(0, exit);
		var expected = Files.readString(output).split("NEXT");
		for (int i = 0; i < sources.size(); i++) {
			assertEquals(words(expected[i]), words(text(sources.get(i))), sources.get(i));
		}
		assertTrue(warnings.all().isEmpty(), warnings.all().toString());
	}

	private static List<String> words(String text) {
		var words = new ArrayList<String>();
		for (var token : Lexer.tokens(text)) {
			words.add(token.text());
		}
		return words;
	}

	/** M0 to M5 are plain, M6 to M11 take two arguments. A macro only uses ones with a lower number, but also as a bare name. */
	private static String randomSource(Random random) {
		var text = new StringBuilder();
		boolean[] known = new boolean[12];
		for (int line = 0; line < 30; line++) {
			int name = random.nextInt(12);
			switch (random.nextInt(6)) {
				case 0, 1 -> {
					if (known[name]) {
						text.append("#undef M").append(name).append('\n');
					}
					known[name] = true;
					text.append("#define M").append(name).append(name < 6 ? " " : "(a, b) ").append(randomTokens(random, name, name >= 6))
							.append('\n');
				}
				case 2 -> {
					text.append(random.nextBoolean() ? "#ifdef M" : "#ifndef M").append(name).append("\nif").append(line)
							.append("\n#else\nelse").append(line)
							.append("\n#endif\n");
				}
				case 3 -> text.append("#if defined(M").append(name).append(") && ").append(random.nextInt(3)).append(" > 1 || !defined M")
						.append(random.nextInt(12)).append("\nif").append(line).append("\n#elif ").append(random.nextInt(2))
						.append("\nelif\n#endif\n");
				default -> text.append(randomTokens(random, 12, false)).append('\n');
			}
		}
		return text.toString();
	}

	private static String randomTokens(Random random, int below, boolean parameters) {
		var text = new StringBuilder();
		int count = random.nextInt(5);
		for (int i = 0; i < count; i++) {
			switch (random.nextInt(parameters ? 7 : 4)) {
				case 0 -> text.append(" x").append(random.nextInt(5));
				case 1 -> text.append(" ").append(random.nextInt(20));
				case 2, 3 -> {
					int name = below == 0 ? 0 : random.nextInt(below);
					if (below == 0) {
						text.append(" y");
					} else if (name >= 6) {
						text.append(" M").append(name).append('(').append(randomTokens(random, Math.min(name, 5), parameters)).append(", ")
								.append(randomTokens(random, name, parameters)).append(')');
					} else {
						text.append(" M").append(name);
					}
				}
				case 4 -> text.append(" a");
				case 5 -> text.append(" b");
				default -> text.append(" x ## a");
			}
		}
		return text.toString();
	}
}
