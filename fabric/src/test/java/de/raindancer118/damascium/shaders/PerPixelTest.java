package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PerPixelTest {
	private static final String VERTEX = """
			#version 430 core
			#pragma STDGL invariant(all)
			invariant gl_Position;
			struct Face { vec4 place; uint color; };
			layout(std430, binding = 9) readonly buffer Faces { Face faces[]; };
			layout(std430, binding = 12) readonly buffer List { uint list[]; };
			uniform mat4 matrix;
			uniform float time;
			uniform bool damascium_Probing;
			uint damascium_quad;
			uint damascium_listed() { return list[gl_VertexID >> 2]; }
			void damascium_readFace() { damascium_quad = damascium_Probing ? 0u : damascium_listed(); }
			void damascium_findFace() { damascium_readFace(); }
			bool damascium_isNear(ivec3 corner, uint side) { return faces[side].place.x > 0.0; }
			float halved(float place) { return place * 0.5; }
			float wave = sin(time);
			int count = 0;
			vec3 place;
			out vec2 light;
			flat out int kind;
			out vec2 iris_pass4_damascium_placeOnFace;
			layout(std430, binding = 14) buffer Moved { uint moved[]; };
			void damascium_outputs() { moved[0] = 1u; }
			void iris_main() {
				count += 1;
				Face face = faces[damascium_quad];
				gl_Position = matrix * vec4(place + face.place.xyz * wave, 1.0);
				light = vec2(halved(place.x), count);
				kind = int(face.color);
				iris_pass4_damascium_placeOnFace = place.xy;
			}
			void main() { damascium_findFace(); place = vec3(gl_VertexID & 3); iris_main(); damascium_outputs(); }
			""";
	private static final String FRAGMENT = """
			#version 430 core
			#extension GL_ARB_texture_gather : enable
			layout(location = 0) out vec4 iris_FragData0;
			uniform float time;
			uniform sampler2D noisetex;
			in vec2 light;
			flat in int kind;
			in vec2 iris_pass4_damascium_placeOnFace;
			vec2 place = iris_pass4_damascium_placeOnFace;
			vec2 damascium_right(vec2 onFace) { return dFdx(onFace); }
			vec2 damascium_up(vec2 onFace) { return dFdy(onFace); }
			float halved(float number) { return number / 2.0; }
			float day = halved(time);
			float brightness = light.x * day;
			const float LEAST = 0.1;
			void iris_main() {
				if (brightness < LEAST) discard;
				iris_FragData0 = vec4(brightness, kind, damascium_right(place).x, gl_FragCoord.z);
			}
			void main() { iris_main(); }
			""";

	@TempDir
	Path folder;

	private static Shader shader(String vertex, String fragment) {
		var shader = new Shader();
		shader.sources.put(Stage.VERTEX, vertex);
		shader.sources.put(Stage.FRAGMENT, fragment);
		shader.depthFragment = fragment.replace("layout(location = 0) out ", "");
		return shader;
	}

	private static String fragment(String vertex, String fragment) {
		return shader(vertex, fragment).ofMarks(0).sources.get(Stage.FRAGMENT);
	}

	private void check(Shader shader) throws Exception {
		if (Files.isExecutable(Glslang.PATH)) {
			assertNull(Glslang.check(folder, shader), () -> shader.sources.toString());
		}
	}

	@Test
	void theCompilerTakesBoth() throws Exception {
		check(shader(VERTEX, FRAGMENT).marking(1));
		check(shader(VERTEX, FRAGMENT).ofMarks(1));
	}

	private static final String BLOCK = "Data { vec2 light; flat int kind; vec2 other[2], more; } ";

	private static String inBlock(String source, String storage, String name) {
		return source.replaceAll("\\b(light|kind)\\b(?= =|\\.x|, dam)", name + ".$1")
				.replace(storage + " vec2 light;", storage + ' ' + BLOCK + name + ';')
				.replace("flat " + storage + " int kind;", "");
	}

	@Test
	void takesBlocksApart() throws Exception {
		var vertex = inBlock(VERTEX, "out", "result");
		var fragment = inBlock(FRAGMENT, "in", "given");
		assertTrue(vertex.contains("result.light = ") && fragment.contains("given.kind, "), fragment);
		check(shader(vertex, fragment));
		check(shader(vertex, fragment).ofMarks(0));
		String merged = fragment(vertex, fragment);
		assertTrue(merged.contains("brightness = damascium_Data_light.x * day;"), merged);
		assertTrue(merged.contains("damascium_vdamascium_Data_light = vec2("), merged);
	}

	@Test
	void anotherThingWithTheNameOfABlockKeepsItWhole() {
		var fragment = inBlock(FRAGMENT, "in", "given").replace("float halved(float number) { return number / 2.0; }",
				"struct Two { vec2 light; };\nfloat halved(float number) { Two given = Two(vec2(number)); return given.light.x / 2.0; }");
		assertThrows(PackException.class, () -> fragment(inBlock(VERTEX, "out", "result"), fragment));
	}

	@Test
	void bothStagesMayUseTheSameNames() {
		String merged = fragment(VERTEX, FRAGMENT);
		assertTrue(merged.contains("float damascium_vhalved(float damascium_vplace)"), merged);
		assertTrue(merged.contains("float halved(float number)"));
		assertEquals(merged.indexOf("uniform float time;"), merged.lastIndexOf("uniform float time;"));
		assertTrue(merged.contains("damascium_vfaces[damascium_vdamascium_quad]"), merged);
		assertTrue(merged.contains("face.place.xyz * damascium_vwave"), "what stands behind a dot belongs to its struct");
	}

	@Test
	void whatOnlyTheDrawingNeedsIsGone() {
		String merged = fragment(VERTEX, FRAGMENT);
		for (var gone : Set.of("list[", "moved", "invariant", "dFdx", "uniform bool damascium_Probing")) {
			assertFalse(merged.contains(gone), gone);
		}
		assertEquals(merged.indexOf("discard"), merged.lastIndexOf("discard"), "only pixels without a mark");
	}

	/** GLSL sets them before main(), but by then nobody knows the corners. */
	@Test
	void valuesThatDependOnThePixelAreSetLater() {
		String merged = fragment(VERTEX, FRAGMENT);
		assertTrue(merged.contains("float brightness;"));
		assertTrue(merged.contains("float day = halved(time);"), "this one does not");
		assertTrue(merged.indexOf("place = iris_pass4_damascium_placeOnFace;") > merged.indexOf("void main()"));
		assertTrue(merged.indexOf("brightness = light.x * day;") > merged.indexOf("light = "));
	}

	/** A variable of ours would hide one of the pack in there. */
	@Test
	void mainOnlyHasNamesOfItsOwn() {
		String merged = fragment(VERTEX, FRAGMENT);
		var main = merged.substring(merged.lastIndexOf("void main()"));
		var declared = Pattern.compile("(?m)^(?:uint|int|vec[234]|DamasciumCorner) (\\w+) =").matcher(main).results()
				.map(found -> found.group(1));
		assertTrue(declared.allMatch(name -> name.startsWith("damascium_")), main);
	}

	/** What belongs to the face has to be read from memory. */
	@Test
	void theFaceIsReadOnce() {
		String merged = fragment(VERTEX, FRAGMENT);
		assertEquals(2, merged.split("damascium_vdamascium_readFace\\(\\)", -1).length - 1, "where it is declared, and in main()");
		assertTrue(merged.contains("void damascium_vdamascium_findFace() {}"), merged);
	}

	/** Packs that only think of blocks nearby calculate at the corners what is not the same all over a large face. */
	@Test
	void theFaceIsCutIntoBlocks() throws Exception {
		String cut = "uint first; int damascium_takeBlock(vec2 seen) { first = uint(seen.x); return seen.y > 0.0 ? 2 : 0; }\n";
		var shader = shader(VERTEX.replace("void iris_main() {", cut + "void iris_main() {\n\tplace.x += float(first);"), FRAGMENT);
		check(shader.ofMarks(0));
		String merged = shader.ofMarks(0).sources.get(Stage.FRAGMENT);
		assertTrue(merged.contains("damascium_begin = damascium_vdamascium_takeBlock(damascium_seen(vec2(0.0)));"), merged);
		assertTrue(merged.indexOf("damascium_vdamascium_readFace();") < merged.indexOf("= damascium_vdamascium_takeBlock("), merged);
		assertFalse(fragment(VERTEX, FRAGMENT).contains("damascium_outside"), "not without a reason");
	}

	/** One corner must not see what another has left. */
	@Test
	void everyCornerBeginsAnew() {
		String merged = fragment(VERTEX, FRAGMENT);
		assertTrue(merged.contains("damascium_vcount = 0;"));
		assertFalse(merged.contains(" damascium_vwave = sin(time);\n\tdamascium_v"), "nobody changes that");
	}

	/** Handing it to a function that changes something else does not make a constant a variable. */
	@Test
	void constantsStayConstant() throws Exception {
		var shader = shader(VERTEX.replace("void iris_main() {", """
				const float sides[2] = float[2](1.0, 2.0);
				void add(float more, inout vec3 to) { to += more; }
				void iris_main() {
					add(sides[gl_VertexID & 1], place);"""), FRAGMENT);
		check(shader);
		check(PerPixel.of(shader, 0));
	}

	@Test
	void whatDependsOnTheSquareOfPixelsIsRefused() {
		for (var asked : Set.of("dFdx(light.x * 2.0)", "fwidth(brightness)", "dFdy(kind)", "texture(noisetex, light).x * gl_FrontFacing",
				"float(gl_PrimitiveID)",
				"interpolateAtCentroid(light).x", "textureQueryLod(noisetex, light).x")) {
			String changed = FRAGMENT.replace("vec4(brightness", "vec4(" + asked);
			assertThrows(PackException.class, () -> fragment(VERTEX, changed), asked);
		}
		assertThrows(PackException.class, () -> fragment(VERTEX.replace("out vec2 light", "noperspective out vec2 light"), FRAGMENT));
		assertThrows(PackException.class, () -> fragment(VERTEX.replace("damascium_listed", "other"), FRAGMENT), "corners from elsewhere");
	}

	/** But the triangle itself says how fast something changes that comes right from its corners. */
	@Test
	void slopesOfWhatComesFromTheCornersAreKnown() throws Exception {
		var shader = shader(VERTEX, FRAGMENT.replace("vec4(brightness", "vec4(dFdx(light).y + fwidth(light.x) * dFdy( light.yx ).x"));
		check(shader.ofMarks(0));
		String merged = shader.ofMarks(0).sources.get(Stage.FRAGMENT);
		assertTrue(merged.contains("vec4((damascium_rightOf_light).y +(damascium_widthOf_light.x) *( damascium_aboveOf_light.yx ).x"),
				merged);
		assertTrue(merged.indexOf("damascium_rightOf_light = ") > merged.indexOf("\nlight = "), merged);
		assertFalse(fragment(VERTEX, FRAGMENT).contains("Of_light"), "only for those who ask");
	}

	/** A variable of the same name in a function is another one. */
	@Test
	void slopesOfOtherVariablesAreRefused() {
		for (var other : Set.of("float f(vec2 light) { return dFdx(light.x); }",
				"float f() { vec2 light = vec2(1.0); return dFdx(light.x); }",
				"float f() { float a = 1.0, light = 2.0; return dFdx(light); }", "float f() { float a, light; return dFdx(light); }",
				"float f() { vec2[2] light; return dFdx(light); }")) {
			String changed = FRAGMENT.replace("void iris_main() {", other + "\nvoid iris_main() {");
			assertThrows(PackException.class, () -> fragment(VERTEX, changed), other);
		}
	}

	/** Whoever draws has to know whether these have smaller sizes. */
	@Test
	void texturesOfAnUnknownSizeAreNamed() {
		var merged = shader(VERTEX, FRAGMENT.replace("vec4(brightness", "vec4(texture(noisetex, light).x"));
		assertEquals(Set.of("noisetex"), merged.ofMarks(0).unsized);
		assertEquals(Set.of(), shader(VERTEX, FRAGMENT).ofMarks(0).unsized);
	}

	/** BSL reads its shadows like that. */
	@Test
	void texturesMayBeHandedToFunctions() throws Exception {
		var shader = shader(VERTEX, FRAGMENT.replace("void iris_main() {", """
				uniform sampler2D shadowtex0, shadowtex1;
				float read(sampler2D map, vec2 place) { return texture(map, place).x; }
				float read(vec2 place, float more, sampler2D map) { return read(map, place * more); }
				void iris_main() {""").replace("vec4(brightness", "vec4(read(shadowtex0, vec2(0, 1)) + read(vec2(0.5), 2.0, shadowtex1)"));
		assertEquals(Set.of("shadowtex0", "shadowtex1"), shader.ofMarks(0).unsized);
		check(shader.ofMarks(0));
	}

	@Test
	void texturesThatCouldBeAnyAreRefused() {
		var shader = shader(VERTEX, FRAGMENT.replace("void iris_main() {", """
				uniform sampler2D maps[2];
				float read(sampler2D map, vec2 place) { return texture(map, place).x; }
				void iris_main() {""").replace("vec4(brightness", "vec4(read(maps[1], vec2(0, 1))"));
		assertThrows(PackException.class, () -> shader.ofMarks(0));
	}
}
