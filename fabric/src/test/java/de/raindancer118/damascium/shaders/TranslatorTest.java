package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TranslatorTest {
	private static final String VERTEX = "varying vec2 uv; void main() { gl_Position = ftransform(); uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy; }";
	private static final Inputs SOLID = Inputs.game(EnumSet.allOf(Inputs.Attribute.class));

	@TempDir
	Path folder;
	private final Warnings warnings = new Warnings();

	private Shader translate(Inputs inputs, AlphaTest alphaTest, Map<Stage, String> sources) throws Exception {
		var results = new Preprocessor.Result[Stage.values().length];
		sources.forEach((stage, source) -> results[stage.ordinal()] = Preprocessor
				.glsl(Unit.glsl(SourceFile.of("test" + stage.ending, source), warnings), null, new Macros(), warnings));
		var shader = Translator.translate("test", results, inputs, alphaTest, warnings);
		if (Files.isExecutable(Glslang.PATH)) {
			assertNull(Glslang.check(folder, shader), () -> shader.sources.toString());
		}
		return shader;
	}

	private Shader translate(String vertex, String fragment) throws Exception {
		return translate(SOLID, AlphaTest.OFF, Map.of(Stage.VERTEX, vertex, Stage.FRAGMENT, fragment));
	}

	private static String flat(String source) {
		return source.replaceAll("\\s+", " ");
	}

	private String fragment(String source) throws Exception {
		return flat(translate(VERTEX, source).sources.get(Stage.FRAGMENT));
	}

	private String vertex(String source) throws Exception {
		return flat(translate(source, "varying vec4 color; void main() { gl_FragData[0] = color; }").sources.get(Stage.VERTEX));
	}

	private String finished(Inputs inputs, String fragment) throws Exception {
		return flat(translate(inputs, AlphaTest.OFF, Map.of(Stage.VERTEX, "#version 330\nvoid main() { gl_Position = gl_Vertex; }",
				Stage.FRAGMENT, fragment)).sources.get(Stage.FRAGMENT));
	}

	private static Inputs finishing() {
		return new Inputs(330, "vec3 iris_from; vec4 iris_done(vec4 color, vec3 place) { return color * place.x; }")
				.vertex("gl_Vertex", "vec4", "vec4(iris_from, 1)").main("iris_from = vec3(gl_VertexID); iris_main();")
				.blend("iris_place", "vec3", "iris_from").finish("iris_done(%s, iris_place)");
	}

	@Test
	void theFirstColorIsFinished() throws Exception {
		assertTrue(finished(finishing(), "void main() { gl_FragData[0] = vec4(1); }")
				.contains("iris_FragData0 = iris_done(iris_FragData0, iris_place);"));
		assertTrue(finished(finishing(), "#version 330\nlayout(location = 0) out vec4 first; void main() { first = vec4(1); }")
				.contains("first = iris_done(first, iris_place);"));
		assertFalse(finished(finishing(), "#version 330\nlayout(location = 0) out vec3 first; void main() { first = vec3(1); }")
				.contains("iris_done"));
		assertFalse(finished(finishing(), "void main() { gl_FragData[1] = vec4(1); }").contains("iris_done"));
	}

	/** Its place is only known after the main() of the inputs. */
	@Test
	void whatIsBlendedIsHandedOnAtTheEnd() throws Exception {
		var shader = translate(finishing(), AlphaTest.OFF,
				Map.of(Stage.VERTEX, "void main() { gl_Position = gl_Vertex; }", Stage.FRAGMENT,
						"void main() { gl_FragData[0] = vec4(1); }"));
		String vertex = flat(shader.sources.get(Stage.VERTEX));
		assertTrue(vertex.contains("iris_from = vec3(gl_VertexID); iris_main(); iris_pass4_iris_place = iris_from;"), vertex);
		assertFalse(vertex.contains("flat"), vertex);
		assertTrue(flat(shader.sources.get(Stage.FRAGMENT)).contains("in vec3 iris_pass4_iris_place;"));
	}

	@Test
	void oldFragmentOutputsGetTheirNumbers() throws Exception {
		var shader = translate(VERTEX, "void main() { gl_FragData[2] = vec4(1); gl_FragColor.rgb = vec3(gl_FragData[2].a); }");
		assertEquals(Set.of(0, 2), shader.outputs);
		assertTrue(shader.sources.get(Stage.FRAGMENT).contains("layout(location = 2) out vec4 iris_FragData2;"), shader.sources.toString());
		assertEquals(Set.of(0, 1, 2, 3, 4, 5, 6, 7),
				translate(VERTEX, "void main() { for (int i = 0; i < 2; i++) gl_FragData[i] = vec4(i); }").outputs);
		assertEquals(Set.of(0, 1, 4), translate(VERTEX, """
				#version 330
				layout(location = 0) out vec4 first; out vec4 outColor4; out vec3 second;
				void main() { first = vec4(1); outColor4 = vec4(1); second = vec3(1); }""").outputs);
		assertEquals(Set.of(0, 1, 2), translate(VERTEX, """
				#version 330
				out vec4 two[2]; out vec4 third;
				void main() { two[0] = vec4(1); two[1] = vec4(1); third = vec4(1); }""").outputs);
	}

	@Test
	void oldTextureFunctionsGetTheirNewNames() throws Exception {
		var shader = translate(VERTEX,
				"""
						uniform sampler2D texture; uniform sampler2DShadow shadowtex0; uniform sampler2D unused; varying vec2 uv;
						void main() { gl_FragColor = texture2D(texture, uv) + texture2DLod(texture, uv, 0.0) * shadow2D(shadowtex0, vec3(uv, 1)).x; }""");
		assertTrue(flat(shader.sources.get(Stage.FRAGMENT)).contains(
				"texture(gtexture, uv) + textureLod(gtexture, uv, 0.0) * vec4(texture(shadowtex0, vec3(uv, 1))).x"));
		assertEquals(
				List.of(new Shader.Uniform("sampler2D", "gtexture", 1, ""), new Shader.Uniform("sampler2DShadow", "shadowtex0", 1, "")),
				shader.samplers);
		// Its own function with a new name of the language has to stay its own
		assertTrue(fragment("vec4 texture(float a) { return vec4(a); } void main() { gl_FragColor = texture(1.0); }")
				.contains("= iris_renamed_texture(1.0)"));
	}

	@Test
	void namesThatMeanSomethingByNowAreReplaced() throws Exception {
		assertTrue(fragment("void main() { vec4 sample = vec4(1); float half = sample.x; gl_FragColor = sample * half; }")
				.contains("iris_FragData0 = iris_renamed_sample * iris_renamed_half;"));
	}

	@Test
	void onlyWhatIsNeededStays() throws Exception {
		var shader = translate(VERTEX, """
				uniform float used; uniform float unused; const float A = 2.0; const float B = A * 2.0;
				struct Light { vec3 color; };
				float never() { return unused; }
				Light light() { return Light(vec3(B)); }
				void main() { gl_FragColor = vec4(light().color, used); }""");
		String source = shader.sources.get(Stage.FRAGMENT);
		assertFalse(source.contains("never") || source.contains("unused") || source.contains("iris_Fog"));
		assertTrue(shader.uniforms.stream().anyMatch(uniform -> uniform.name().equals("used")));
		assertTrue(shader.uniforms.stream().noneMatch(uniform -> uniform.name().equals("unused")));
	}

	@Test
	void whatTheStagesPassOnFitsTogether() throws Exception {
		// Not written, another type, not read, and an integer without "flat"
		var shader = translate("""
				#version 130
				out vec4 other; out float ignored; out int id;
				void main() { gl_Position = ftransform(); other = vec4(1); ignored = 2.0; id = 3; }""", """
				#version 130
				in vec3 missing; in vec2 other; in int id;
				void main() { gl_FragColor = vec4(missing, other.y) * id; }""");
		String vertex = flat(shader.sources.get(Stage.VERTEX));
		assertTrue(vertex.contains("out vec3 missing;") && vertex.contains("missing = vec3(0);"));
		assertTrue(vertex.contains("out vec2 other;") && vertex.contains("other = vec2(iris_own_other);"));
		assertTrue(vertex.contains("flat out int id;"));
		assertFalse(vertex.contains("out float ignored"));
	}

	@Test
	void attributesComeInTheTypeOfThePack() throws Exception {
		String source = "attribute %s mc_Entity; varying vec4 color; void main() { gl_Position = ftransform(); color = vec4(mc_Entity.x); }";
		var inputs = new Inputs(330, "").vertex("mc_Entity", "int", "gl_VertexID");
		String fragment = "varying vec4 color; void main() { gl_FragColor = color; }";
		assertTrue(flat(translate(inputs, AlphaTest.OFF, Map.of(Stage.VERTEX, source.formatted("vec4"), Stage.FRAGMENT, fragment)).sources
				.get(Stage.VERTEX))
				.contains("vec4 mc_Entity = vec4(gl_VertexID, 0, 0, 1);"));
		assertTrue(vertex(source.formatted("vec2")).contains("in vec2 mc_Entity;"));
	}

	@Test
	void missingPartsOfTheVertexHaveTheirUsualValues() throws Exception {
		String source = """
				varying vec4 color;
				void main() { gl_Position = ftransform(); color = gl_Color + vec4(gl_Normal, 1) + gl_MultiTexCoord0 + gl_MultiTexCoord1 + gl_MultiTexCoord2; }""";
		String fragment = "varying vec4 color; void main() { gl_FragColor = color; }";
		String empty = flat(translate(Inputs.game(Set.of()), AlphaTest.OFF, Map.of(Stage.VERTEX, source, Stage.FRAGMENT, fragment)).sources
				.get(Stage.VERTEX));
		assertTrue(
				empty.contains(
						"color = (iris_ColorModulator) + vec4((vec3(0, 0, 1)), 1) + (vec4(vec2(0.5), 0, 1)) + (vec4(ivec2(240), 0, 1))"),
				empty);
		assertEquals(1, empty.split(" in ").length - 1, empty);
		assertTrue(vertex(source).contains("in ivec2 iris_UV2;"));
	}

	@Test
	void newNamesWorkWithoutADeclaration() throws Exception {
		String vertex = vertex("""
				#version 130
				out vec4 color;
				void main() { gl_Position = projectionMatrix * modelViewMatrix * vec4(vaPosition + chunkOffset, 1); color = vaColor; }""");
		assertTrue(vertex.contains("mat4 projectionMatrix = ("), vertex);
		assertTrue(vertex.contains("vec3 vaPosition = "), vertex);
	}

	@Test
	void valuesOfAnObjectReachTheFragmentShader() throws Exception {
		var shader = translate(VERTEX,
				"uniform vec4 entityColor; uniform int entityId; void main() { gl_FragColor = entityColor * entityId; }");
		assertTrue(flat(shader.sources.get(Stage.FRAGMENT)).contains("flat in vec4 iris_pass4_entityColor;"));
		assertTrue(flat(shader.sources.get(Stage.VERTEX)).contains("iris_pass4_entityId = iris_Entity.x;"), shader.sources.toString());
		assertTrue(shader.uniforms.stream().noneMatch(uniform -> uniform.name().startsWith("entity")));
		assertEquals("iris_overlay", shader.samplers.getFirst().name());
		assertTrue(vertex(
				"attribute int blockEntityId; varying vec4 color; void main() { gl_Position = ftransform(); color = vec4(blockEntityId); }")
				.contains("int blockEntityId = iris_Entity.y;"));
	}

	/** Shrimple forgets one of them for the hand, and Iris knows them anyway. */
	@Test
	void theNumbersOfAnObjectWorkWithoutADeclaration() throws Exception {
		String main = "varying vec4 color; void main() { gl_FragColor = color * currentRenderedItemId * blockEntityId; }";
		var shader = translate(VERTEX, "uniform int blockEntityId; " + main);
		assertTrue(flat(shader.sources.get(Stage.VERTEX)).contains("iris_pass4_currentRenderedItemId = iris_Entity.z;"),
				shader.sources.toString());
		shader = translate(Inputs.game(EnumSet.of(Inputs.Attribute.COLOR)), AlphaTest.OFF,
				Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, main));
		assertTrue(flat(shader.sources.get(Stage.FRAGMENT)).contains("uniform int currentRenderedItemId;"), shader.sources.toString());
		assertFalse(fragment("void main() { gl_FragColor = vec4(1); }").contains("entityId"));
	}

	@Test
	void theAlphaTestComesLast() throws Exception {
		String fragment = "void main() { gl_FragData[0] = vec4(0.5); if (gl_FragCoord.x > 3.0) return; }";
		var stages = Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, fragment);
		assertTrue(flat(translate(SOLID, new AlphaTest(">", 0.1F), stages).sources.get(Stage.FRAGMENT))
				.contains("if (!(iris_FragData0.a > 0.1)) discard;"), stages.toString());
		assertFalse(translate(SOLID, AlphaTest.OFF, stages).sources.get(Stage.FRAGMENT).contains("discard"));
		var shader = translate(SOLID, AlphaTest.VERTEX, stages);
		assertTrue(flat(shader.sources.get(Stage.FRAGMENT)).contains("iris_FragData0.a > iris_pass4_iris_vertexAlpha"),
				shader.sources.toString());
		assertTrue(flat(shader.sources.get(Stage.VERTEX)).contains("iris_pass4_iris_vertexAlpha = iris_Color.a;"));
	}

	@Test
	void linesAreWidenedWithTheMainOfThePack() throws Exception {
		var shader = translate(Inputs.lines(), AlphaTest.OFF,
				Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, "void main() { gl_FragColor = vec4(1); }"));
		String vertex = flat(shader.sources.get(Stage.VERTEX));
		assertTrue(vertex.contains("iris_offset = iris_Normal; iris_main();"), vertex);
		assertEquals(Matrices.LINE_WIDTH.startsWith("uniform"), shader.uniforms.stream().anyMatch(uniform -> uniform.name().equals("iris_LineWidth")));
	}

	@Test
	void aConstThatIsNotConstantLosesTheWord() throws Exception {
		String source = fragment(
				"""
						uniform float time;
						void main() { const float a = 2.0; const float b = a * sin(a); const float c = time * a; const float d = c; gl_FragColor = vec4(a, b, c, d); }""");
		assertTrue(source.contains("const float a = 2.0; const float b = a * sin(a); float c = time * a; float d = c;"), source);
	}

	@Test
	void redeclaredBuiltInsStay() throws Exception {
		var shader = translate(
				"#version 330 compatibility\nout float gl_ClipDistance[1]; void main() { gl_Position = ftransform(); gl_ClipDistance[0] = 1.0; }",
				"#version 330 compatibility\nlayout(origin_upper_left) in vec4 gl_FragCoord; void main() { gl_FragData[0] = gl_FragCoord; }");
		assertTrue(shader.sources.get(Stage.VERTEX).contains("out float gl_ClipDistance[1];"));
		assertTrue(shader.sources.get(Stage.FRAGMENT).contains("layout(origin_upper_left) in vec4 gl_FragCoord;"));
	}

	@Test
	void geometryShadersGetEverythingForEveryVertex() throws Exception {
		var shader = translate(SOLID, AlphaTest.OFF, Map.of(Stage.VERTEX,
				"#version 330 compatibility\nout vec2 uvV; void main() { gl_Position = ftransform(); uvV = vec2(1); }",
				Stage.GEOMETRY,
				"""
						#version 330 compatibility
						layout(triangles) in; layout(triangle_strip, max_vertices = 3) out;
						in vec2 uvV[]; out vec2 uv;
						void main() { for (int i = 0; i < 3; i++) { gl_Position = gl_in[i].gl_Position; uv = uvV[i]; EmitVertex(); } EndPrimitive(); }""",
				Stage.FRAGMENT,
				"#version 330 compatibility\nin vec2 uv; in vec3 missing; uniform int entityId; void main() { gl_FragData[0] = vec4(uv, missing.x, entityId); }"));
		String geometry = flat(shader.sources.get(Stage.GEOMETRY));
		assertTrue(geometry.contains("void iris_EmitVertex() {") && geometry.contains("missing = vec3(0);"), geometry);
		assertTrue(geometry.contains("iris_pass4_entityId = iris_pass3_entityId[0];"), geometry);
	}

	@Test
	void stagesWithTheSameBuiltInBlockShareTheVersionOfTheInputs() throws Exception {
		var shader = translate(new Inputs(460, ""), AlphaTest.OFF,
				Map.of(Stage.VERTEX, "#version 430\nvoid main() { gl_Position = vec4(1); }", Stage.GEOMETRY, """
						#version 430
						layout(triangles) in; layout(triangle_strip, max_vertices = 3) out;
						void main() { for (int i = 0; i < 3; i++) { gl_Position = gl_in[i].gl_Position; EmitVertex(); } }""",
						Stage.FRAGMENT, "#version 430\nvoid main() { gl_FragData[0] = vec4(1); }"));
		assertTrue(shader.reshapes());
		assertTrue(shader.sources.get(Stage.GEOMETRY).startsWith("#version 460 core\n"));
		assertTrue(shader.sources.get(Stage.FRAGMENT).startsWith("#version 430 core\n"));
	}

	@Test
	void farTerrainHasNoTexturesUnlessThePackKnowsBetter() throws Exception {
		String main = "void main() { gl_FragData[0] = dh_hasTexture() ? dh_sampleTexture() : vec4(1); }";
		var shader = translate(SOLID, AlphaTest.OFF, Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, main));
		assertFalse(shader.reshapes());
		assertTrue(shader.sources.get(Stage.FRAGMENT).contains("bool dh_hasTexture() { return false; }"));
		String own = "bool dh_hasTexture() { return true; } vec4 dh_sampleTexture() { return vec4(0.5); } ";
		assertFalse(translate(SOLID, AlphaTest.OFF, Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, own + main)).sources.get(Stage.FRAGMENT)
				.contains("return false"));
	}

	private Shader depthFirst(String fragment) throws Exception {
		var inputs = Inputs.game(EnumSet.allOf(Inputs.Attribute.class)).depthFirst();
		return translate(inputs, new AlphaTest(">", 0.1F), Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, fragment));
	}

	@Test
	void theDepthCanBeDrawnWithoutTheColors() throws Exception {
		var shader = depthFirst(
				"""
						#version 430 compatibility
						layout(depth_any) out float gl_FragDepth; layout(location = 0) out vec4 first; out vec4 more[2]; uniform sampler2D tex; in vec2 uv;
						void change(out vec4 to) { to = vec4(1); }
						void main() { first = texture(tex, uv); change(more[1]); if (first.a < 0.5) discard; gl_FragDepth = 0.5; }""");
		var depth = shader.depthOnly();
		if (Files.isExecutable(Glslang.PATH)) {
			assertNull(Glslang.check(folder, depth), () -> depth.sources.toString());
		}
		String source = flat(depth.sources.get(Stage.FRAGMENT));
		assertTrue(source.contains("; vec4 first; vec4 more[2];"), source);
		assertEquals(Set.of(0, 1, 2), shader.outputs);
		assertFalse(source.contains("location"), source);
		assertTrue(source.contains("out float gl_FragDepth;") && source.contains("void change(out vec4 to)") && source.contains("discard"),
				source);
		assertEquals(shader.sources.get(Stage.VERTEX), depth.sources.get(Stage.VERTEX));
		assertTrue(
				shader.sources.get(Stage.VERTEX).startsWith("#version " + Matrices.VERSION + " core\n#pragma STDGL invariant(all)\ninvariant gl_Position;\n"));
		assertEquals(Set.of(), depth.outputs);
		assertNotEquals(shader.hash(), depth.hash());

		var old = depthFirst("void main() { gl_FragData[0] = vec4(0.5); }").depthOnly().sources.get(Stage.FRAGMENT);
		assertTrue(old.contains("if (!(iris_FragData0.a > 0.1)) discard;") && !old.contains("out "), old);
	}

	@Test
	void whatStoresSomethingHasNoDepthProgram() throws Exception {
		for (var line : List.of("imageStore(image, ivec2(0), vec4(1));", "data[1] = 2.0;", "atomicCounterIncrement(counter);",
				"color = texture(colortex3, vec2(0));", "color = texture(depthtex1, vec2(0));")) {
			var shader = depthFirst(
					"""
							#version 430 compatibility
							layout(rgba8) uniform image2D image; layout(std430, binding = 1) buffer Data { float data[]; }; layout(binding = 0) uniform atomic_uint counter;
							uniform sampler2D colortex3; uniform sampler2D depthtex1; out vec4 color;
							void main() { color = vec4(1); LINE }"""
							.replace("LINE", line));
			assertNull(shader.depthOnly(), line);
			assertFalse(shader.sources.get(Stage.VERTEX).contains("#pragma"), line);
		}
		assertNull(translate(VERTEX, "void main() { gl_FragColor = vec4(1); }").depthOnly());
	}

	/** The sky, for example, is finished long before the terrain. */
	@Test
	void picturesThatNobodyChangesMayBeRead() throws Exception {
		String fragment = """
				#version 430 compatibility
				uniform sampler2D colortex3; uniform sampler2D gaux4; uniform sampler2D depthtex1; layout(rgba8) uniform readonly image2D colorimg5; out vec4 color;
				void main() { color = LOOK; }""";
		var looks = Map.of("colortex3", "texture(colortex3, vec2(0))", "gaux4", "texture(gaux4, vec2(0))", "depthtex1",
				"texture(depthtex1, vec2(0))", "colorimg5", "imageLoad(colorimg5, ivec2(0))");
		for (var changed : looks.keySet()) {
			for (var look : looks.entrySet()) {
				var inputs = Inputs.game(EnumSet.allOf(Inputs.Attribute.class)).depthFirst().changing(changed::equals);
				var shader = translate(inputs, AlphaTest.OFF,
						Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT, fragment.replace("LOOK", look.getValue())));
				assertEquals(look.getKey().equals(changed), shader.depthOnly() == null, look.getKey() + " while " + changed + " changes");
			}
		}
	}

	/** With outputs of every kind, and one that the pack never writes. */
	@Test
	void hiddenPixelsLoseTheirColorsOnly() throws Exception {
		var inputs = Inputs.game(EnumSet.allOf(Inputs.Attribute.class)).hiddenIf("gl_FragCoord.x < 8.0");
		var shader = translate(inputs, new AlphaTest(">", 0.1F),
				Map.of(Stage.VERTEX, VERTEX, Stage.FRAGMENT,
						"""
								#version 430 compatibility
								layout(depth_any) out float gl_FragDepth; layout(location = 0) out vec4 first; out uvec2 more[2]; out float never; uniform sampler2D tex; in vec2 uv;
								void main() { first = texture(tex, uv); more[1] = uvec2(1); if (first.a < 0.5) discard; gl_FragDepth = 0.5; }"""));
		if (Files.isExecutable(Glslang.PATH)) {
			assertNull(Glslang.check(folder, shader), () -> shader.sources.toString());
		}
		String source = flat(shader.sources.get(Stage.FRAGMENT));
		assertTrue(source.contains("void main() { if (gl_FragCoord.x < 8.0) { iris_main(); first = vec4(0); "
				+ "for (int i = 0; i < more.length(); i++) more[i] = uvec2(0); } else { iris_main(); } }"), source);
		assertFalse(shader.sources.get(Stage.VERTEX).contains("8.0"));
	}

	@Test
	void sameProgramsHaveTheSameHash() throws Exception {
		String fragment = "uniform float unused; void main() { gl_FragColor = vec4(1); }";
		String hash = translate(VERTEX, fragment).hash();
		assertEquals(hash, translate(VERTEX, fragment.replace("unused", "other")).hash());
		assertNotEquals(hash, translate(VERTEX, fragment.replace("vec4(1)", "vec4(2)")).hash());
	}

	/** Whatever stands in a pack, it may only end in an error that says so. */
	@Test
	void brokenSourcesNeverDoMoreThanFail() {
		String source = """
				#version 330 compatibility
				struct Light { vec3 color; float a[2]; }; const float A = 2.0; uniform sampler2D tex; uniform Block { vec4 b; }; in vec2 uv, other[2];
				layout(location = 1) out vec4 outColor1; vec3 f(const in float x, inout vec2 y) { return shadow2D(tex, vec3(x, y)).rgb; }
				void main() { const vec2 c = uv * A; Light l = Light(vec3(1), float[2](1.0, 2.0)); gl_FragData[0] = texture2D(tex, c) * gl_Fog.density; }""";
		var tokens = new ArrayList<>(List.of(Lexer.tokens(source.substring(source.indexOf('\n')))));
		var random = new Random(1);
		int fine = 0;
		for (int i = 0; i < 20000; i++) {
			var broken = new ArrayList<>(tokens);
			for (int k = random.nextInt(4); k >= 0; k--) {
				int at = random.nextInt(broken.size());
				switch (random.nextInt(4)) {
					case 0 -> broken.remove(at);
					case 1 -> broken.add(at, tokens.get(random.nextInt(tokens.size())));
					case 2 -> broken.set(at, tokens.get(random.nextInt(tokens.size())));
					default -> broken.subList(at, broken.size()).clear();
				}
				if (broken.isEmpty()) {
					break;
				}
			}
			String text = Token.print(broken);
			var results = new Preprocessor.Result[Stage.values().length];
			for (var stage : List.of(Stage.VERTEX, Stage.FRAGMENT)) {
				results[stage.ordinal()] = Preprocessor.glsl(Unit.glsl(SourceFile.of("test", text), warnings), null, new Macros(),
						warnings);
			}
			try {
				Translator.translate("test", results, SOLID, AlphaTest.OFF, new Warnings());
				fine++;
			} catch (PackException expected) {
				// The message says what is wrong
			} catch (RuntimeException | StackOverflowError wrong) {
				throw new AssertionError(text, wrong);
			}
		}
		assertTrue(fine > 1000, fine + " were fine");
	}

	/** The driver may complain about it, but reading it must not end the game. */
	@Test
	void aLayoutWithoutItsBracketsIsNoLayout() {
		var results = new Preprocessor.Result[Stage.values().length];
		results[Stage.VERTEX.ordinal()] = Preprocessor.glsl(
				Unit.glsl(SourceFile.of("test", "uniform(layout Block location = 4) float x; void main() { gl_Position = vec4(x); }"),
						warnings),
				null, new Macros(), warnings);
		assertEquals("x", Translator.translate("test", results, SOLID, AlphaTest.OFF, warnings).uniforms.getFirst().name());
	}

	@Test
	void brokenProgramsEndInAnError() {
		assertThrows(PackException.class, () -> translate(VERTEX, "void other() {}"));
		assertThrows(PackException.class, () -> translate(VERTEX, "uniform float iris_mine; void main() {}"));
		assertThrows(PackException.class, () -> translate(VERTEX, "void main() { gl_FragColor = vec4(1);"));
		String deep = "shadow2D(s, ".repeat(5000) + "vec3(0)" + ")".repeat(5000);
		assertThrows(PackException.class,
				() -> translate(VERTEX, "uniform sampler2DShadow s; void main() { gl_FragColor = " + deep + "; }"));
	}
}
