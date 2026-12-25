package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DistantInputsTest {
	private static final String VERTEX = """
			#version 130
			flat out int material; out vec2 light; out vec4 color; out vec3 normal;
			void main() {
				gl_Position = ftransform();
				gl_Position = gl_ProjectionMatrix * gl_ModelViewMatrix * gl_Vertex;
				material = dhMaterialId;
				light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy + (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
				color = gl_Color;
				normal = normalize(gl_NormalMatrix * gl_Normal);
			}
			""";
	private static final String FRAGMENT = """
			#version 130
			flat in int material; in vec2 light; in vec4 color; in vec3 normal;
			uniform sampler2D dhDepthTex0; uniform float dhFarPlane; uniform mat4 dhProjectionInverse;
			void main() {
				if (texelFetch(dhDepthTex0, ivec2(gl_FragCoord.xy), 0).r < 1.0 && material == DH_BLOCK_WATER) discard;
				gl_FragData[0] = color * vec4(normal, light.x) * dhFarPlane + dhProjectionInverse[3];
			}
			""";

	/** What the pack needs of FarTerrain.inputs and FarLook. */
	private static final String CORNERS = """
			uvec4 iris_Place = uvec4(gl_VertexID); vec4 iris_Color = vec4(1); uvec4 iris_Extra = uvec4(0);
			vec3 damascium_from = vec3(0); vec2 damascium_onFace = vec2(0); uvec2 damascium_pattern = uvec2(1);
			void damascium_inputs() {} void damascium_outputs() {}
			vec4 iris_vertex() { return vec4(damascium_from, 1); }
			vec3 damascium_graded(vec3 color, vec3 from) { return color; }
			vec2 farSizeOf(uvec2 pattern) { return vec2(pattern); }
			float farShade(vec2 onFace, vec2 pixel, uvec2 pattern) { return 0.1 * onFace.x; }
			vec3 farPattern(sampler2D atlas, vec2 onFace, vec2 right, vec2 up, uvec2 pattern) { return texture(atlas, onFace).rgb; }
			vec4 farBlade(sampler2D atlas, vec2 onFace, uvec2 pattern) { return texture(atlas, onFace); }
			""";

	@TempDir
	Path folder;

	@BeforeEach
	void needsGlslang() {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
	}

	private Shader translate(ProgramId id, Inputs inputs) throws Exception {
		return translate(id, FRAGMENT, inputs);
	}

	private Shader translate(ProgramId id, String fragment, Inputs inputs) throws Exception {
		var shaders = Files.createDirectories(folder.resolve("shaders"));
		Files.writeString(shaders.resolve(id.file + ".vsh"), VERTEX);
		Files.writeString(shaders.resolve(id.file + ".fsh"), fragment);
		var macros = StandardMacros.of("1.21.1", "1.8.8", "LINUX", "4.6.0", "4.60", "NVIDIA Corporation", "RTX", List.of());
		try (var pack = ShaderPack.open(folder, Map.of(), macros, Set.of())) {
			return pack.dimension("minecraft:overworld").program(id).translate(inputs, AlphaTest.OFF);
		}
	}

	private static void hasAll(List<String> attributes, Shader shader) {
		for (var name : attributes) {
			assertTrue(shader.sources.get(Stage.VERTEX).contains(name), name);
		}
	}

	@Test
	void terrainReadsWhatDistantHorizonsHasInItsVertices() throws Exception {
		for (var id : List.of(ProgramId.DH_TERRAIN, ProgramId.DH_WATER, ProgramId.DH_SHADOW)) {
			var shader = translate(id, DistantInputs.terrain(null));
			assertNull(Glslang.check(folder, shader));
			hasAll(DistantInputs.TERRAIN, shader);
		}
	}

	/** The driver only leaves out the rest of the program if nothing of it is needed any more. */
	@Test
	void whatNearTerrainCoversHasNoColor() throws Exception {
		var shader = translate(ProgramId.DH_TERRAIN, DistantInputs.opaqueTerrain(null));
		assertNull(Glslang.check(folder, shader));
		hasAll(DistantInputs.TERRAIN, shader);
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains("if (iris_isBehindNear()) { iris_main(); iris_FragData0 = vec4(0); } else { iris_main(); }"),
				fragment);
		assertFalse(shader.sources.get(Stage.VERTEX).contains("Near"));
		assertTrue(shader.samplers.stream().anyMatch(sampler -> sampler.name().equals("iris_NearDepth")));
		assertFalse(translate(ProgramId.DH_WATER, DistantInputs.terrain(null)).sources.get(Stage.FRAGMENT).contains("Near"));
	}

	/** Also if functions of the pack call something else like its color. */
	@Test
	void eachPixelHasAColorOfItsOwn() throws Exception {
		var shaders = Files.createDirectories(folder.resolve("shaders"));
		String pack = FRAGMENT.replace("void main() {", "vec4 half(vec4 color) { color *= 0.5; return color; }\nvoid main() {")
				.replace("= color *", "= half(color) * color.a *");
		var shader = translate(ProgramId.DH_TERRAIN, pack, DistantInputs.opaqueTerrain(CORNERS));
		assertNull(Glslang.check(shaders, shader));
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains("vec4 iris_own_color = damascium_times(color, damascium_patterned("), fragment);
		assertTrue(fragment.contains("half(iris_own_color) * iris_own_color.a"), fragment);
	}

	@Test
	void plantsHaveHoles() throws Exception {
		var shader = translate(ProgramId.DH_TERRAIN, DistantInputs.plants(CORNERS));
		assertNull(Glslang.check(folder, shader));
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains(").a < 0.1) discard; if (iris_isBehindNear()) { iris_main();"), fragment);
		assertTrue(shader.sources.get(Stage.VERTEX).contains("int dhMaterialId = 1;"), shader.sources.get(Stage.VERTEX));
	}

	@Test
	void boxesReadWhatDistantHorizonsHasInItsVertices() throws Exception {
		var shader = translate(ProgramId.DH_GENERIC, DistantInputs.boxes());
		assertNull(Glslang.check(folder, shader));
		hasAll(DistantInputs.BOXES, shader);
	}

	@Test
	void aRealPackDrawsThem() throws Exception {
		RealPackTest.needsThePack();
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
				for (var id : List.of(ProgramId.DH_TERRAIN, ProgramId.DH_WATER)) {
					var program = pack.dimension(dimension).program(id);
					assertEquals(id.file, program.name);
					var inputs = id == ProgramId.DH_TERRAIN ? DistantInputs.opaqueTerrain(null) : DistantInputs.terrain(null);
					assertNull(Glslang.check(folder, program.translate(inputs, AlphaTest.OFF)));
				}
				assertNull(Glslang.check(folder,
						pack.dimension(dimension).program(ProgramId.DH_GENERIC).translate(DistantInputs.boxes(), AlphaTest.OFF)));
			}
		}
	}
}
