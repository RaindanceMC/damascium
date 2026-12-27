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
	private static final Macros MACROS = StandardMacros.of("1.21.1", "1.8.8", "LINUX", "4.6.0", "4.60", "NVIDIA Corporation", "RTX",
			List.of());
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
			uvec2 damascium_end = uvec2(0); uvec4 damascium_part = uvec4(1); bool damascium_isCut = false; uint damascium_side = 1u;
			struct FarEntry { uint words[5]; }; struct FarPlace { ivec3 corner; uint about; };
			FarEntry damascium_face = FarEntry(uint[5](0u, 0u, 0u, 0u, 0u)); FarPlace damascium_section = FarPlace(ivec3(0), 1u);
			uniform ivec3 damascium_CameraBlock; uniform vec3 damascium_CameraOffset; uint damascium_corners[6] = uint[6](0u, 0u, 0u, 0u, 0u, 0u);
			uvec3 farPlace(uint first, uint second) { return uvec3(first, second, 0u); }
			ivec3 farSection(ivec3 corner, uint side) { return corner >> 4; } bool damascium_gone = false;
			void damascium_inputs() {} void damascium_outputs() {}
			vec4 iris_vertex() { return vec4(damascium_from, 1); }
			vec3 damascium_graded(vec3 color, vec3 from) { return color; }
			vec2 farSizeOf(uvec2 pattern) { return vec2(pattern); }
			float farShade(vec2 onFace, vec2 pixel, uvec2 pattern) { return 0.1 * onFace.x; }
			vec3 farPattern(sampler2D atlas, vec2 onFace, vec2 right, vec2 up, uvec2 pattern) { return texture(atlas, onFace).rgb; }
			vec4 farBlade(sampler2D atlas, vec2 onFace, uvec2 pattern) { return texture(atlas, onFace); }
			struct FarTexture { vec4 area; vec4 perMean; vec4 block; };
			layout(std430, binding = 13) readonly buffer DamasciumTextures { FarTexture farTextures[]; };
			const uint FAR_WATER = 12u; uint damascium_texture = 1u;
			vec2 farWay(uint side) { return vec2(1.0); }
			uvec3 farSize(uint side, uint along, uint across) { return uvec3(along, 0u, across); }
			vec3 farTint(vec3 color, uint number) { return color; }
			float damascium_cleared(float alpha, vec3 from) { return alpha; }
			float damascium_strengthened(float part, vec3 from) { return part; }
			float damascium_waves(vec3 from, float pixel, float share) { return 1.0; }
			uniform vec4 damascium_Ring; bool damascium_isShared = true;
			float ringEnd(vec2 pixel, vec2 range, float turn) { return range.x; }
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
		return translate(id, VERTEX, fragment, inputs);
	}

	private Shader translate(ProgramId id, String vertex, String fragment, Inputs inputs) throws Exception {
		var shaders = Files.createDirectories(folder.resolve("shaders"));
		Files.writeString(shaders.resolve(id.file + ".vsh"), vertex);
		Files.writeString(shaders.resolve(id.file + ".fsh"), fragment);
		try (var pack = ShaderPack.open(folder, Map.of(), MACROS, Set.of())) {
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
		var shader = translate(ProgramId.DH_TERRAIN, DistantInputs.plants(CORNERS, 0));
		assertNull(Glslang.check(folder, shader));
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains(").a < 0.1) discard; if (iris_isBehindNear()) { iris_main();"), fragment);
		assertTrue(shader.sources.get(Stage.VERTEX).contains("int dhMaterialId = 1;"), shader.sources.get(Stage.VERTEX));
	}

	/** Leaves are brighter than grass in many packs, so one that asks for it can tell them apart and knows the tips of the blades. */
	@Test
	void packsCanTellPlantsFromLeaves() throws Exception {
		String source = VERTEX.replace("material = dhMaterialId;", "material = dhMaterialId + int(gl_MultiTexCoord0.y);");
		var shader = translate(ProgramId.DH_TERRAIN, source, FRAGMENT, DistantInputs.plants(CORNERS, 16));
		assertNull(Glslang.check(folder, shader));
		String vertex = shader.sources.get(Stage.VERTEX);
		assertTrue(vertex.contains("int dhMaterialId = 16;"), vertex);
		assertTrue(vertex.contains("1u - damascium_end.y"), vertex);
	}

	/** What packs ask for that only think of blocks nearby. */
	private static final String VERTEX_NEARBY = """
			#version 120
			attribute vec4 mc_Entity; attribute vec2 mc_midTexCoord; attribute vec4 at_tangent; attribute vec3 at_midBlock;
			varying vec2 texcoord; varying vec2 light; varying vec4 color; varying vec3 normal; varying float block; varying vec4 tangent;
			uniform mat4 gbufferModelViewInverse; uniform vec3 cameraPosition; uniform vec3 chunkOffset;
			void main() {
				vec4 place = gbufferModelViewInverse * gl_ModelViewMatrix * gl_Vertex;
				if (mc_Entity.x == 10001.0 && gl_MultiTexCoord0.t < mc_midTexCoord.t) place.x += 0.1 * at_midBlock.y;
				gl_Position = gl_ProjectionMatrix * gl_ModelViewMatrix * place;
				texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy + sign(gl_MultiTexCoord0.xy - mc_midTexCoord) * 0.001;
				light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
				color = gl_Color;
				normal = normalize(gl_NormalMatrix * gl_Normal);
				block = mc_Entity.x;
				tangent = at_tangent;
			}
			""";
	private static final String FRAGMENT_NEARBY = """
			#version 120
			varying vec2 texcoord; varying vec2 light; varying vec4 color; varying vec3 normal; varying float block; varying vec4 tangent;
			uniform sampler2D texture; uniform sampler2D lightmap; uniform sampler2D normals; uniform sampler2D depthtex1;
			uniform mat4 gbufferProjectionInverse; uniform float near; uniform float far; uniform vec4 entityColor; uniform float viewWidth;
			void main() {
				vec4 view = gbufferProjectionInverse * vec4(gl_FragCoord.xyz * 2.0 - 1.0, 1.0);
				vec4 albedo = texture2D(texture, texcoord) * color;
				albedo.rgb = mix(albedo.rgb, entityColor.rgb, entityColor.a) * texture2D(lightmap, light).rgb;
				float edge = near / (far - gl_FragCoord.z) + view.z / view.w + texture2D(normals, texcoord).x;
			/* DRAWBUFFERS:02 */
				gl_FragData[0] = albedo;
				gl_FragData[1] = vec4(normal * tangent.w, edge + block);
			}
			""";

	private Shader nearby(ProgramId id, Inputs inputs) throws Exception {
		var shaders = Files.createDirectories(folder.resolve("shaders"));
		Files.writeString(shaders.resolve(id.file + ".vsh"), VERTEX_NEARBY);
		Files.writeString(shaders.resolve(id.file + ".fsh"), FRAGMENT_NEARBY);
		try (var pack = ShaderPack.open(folder, Map.of(), MACROS, Set.of())) {
			return pack.dimension("minecraft:overworld").program(id).translate(inputs, AlphaTest.OFF);
		}
	}

	/** Its depth begins further away than that of the game, so whatever looks at it has to know. */
	@Test
	void programsForBlocksDrawFarTerrain() throws Exception {
		var shader = nearby(ProgramId.TERRAIN, DistantInputs.nearby(CORNERS, false));
		assertNull(Glslang.check(folder, shader));
		String vertex = shader.sources.get(Stage.VERTEX);
		assertTrue(vertex.contains("vec4 mc_Entity = damascium_blockOfFace();"), vertex);
		assertTrue(vertex.contains("int damascium_takeBlock("), "PerPixel needs it");
		assertFalse(vertex.contains("in vec"), vertex);
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains("mat4 gbufferProjectionInverse = iris_ProjMatInverse;"), fragment);
		assertTrue(fragment.contains("float near = 4.0;"), fragment);
		assertTrue(fragment.contains("damascium_times(color, damascium_patterned("), fragment);
		assertNull(Glslang.check(folder, shader.depthOnly()));
	}

	@Test
	void programsForBlocksDrawPlantsFarAway() throws Exception {
		var shader = nearby(ProgramId.TERRAIN, DistantInputs.nearby(CORNERS, true));
		assertNull(Glslang.check(folder, shader));
		assertTrue(shader.sources.get(Stage.FRAGMENT).contains(").a < 0.1) discard;"));
	}

	/** Water is compared with what is behind it, so it needs the depth of the game. */
	@Test
	void programsForBlocksDrawFarWater() throws Exception {
		var shader = nearby(ProgramId.WATER, DistantInputs.waterNearby(CORNERS, true));
		assertNull(Glslang.check(folder, shader));
		String fragment = shader.sources.get(Stage.FRAGMENT);
		assertTrue(fragment.contains("uniform mat4 gbufferProjectionInverse;"), fragment);
		assertTrue(fragment.contains("uniform float near;"), fragment);
		assertTrue(fragment.contains("if (damascium_isHidden() || damascium_isBeforeRing(damascium_shared, damascium_place)) discard;"),
				fragment);
		assertTrue(fragment.contains("damascium_cleared("), fragment);
		assertFalse(fragment.contains("damascium_waves"), fragment);
	}

	/** On the map of shadows faces are off by a part of their size, and must not shade themselves. */
	@Test
	void programsForBlocksDrawFarShadows() throws Exception {
		for (boolean isWater : new boolean[] {false, true}) {
			var shader = nearby(ProgramId.SHADOW, DistantInputs.shadowNearby(CORNERS, isWater));
			assertNull(Glslang.check(folder, shader));
			String vertex = shader.sources.get(Stage.VERTEX);
			assertTrue(vertex.contains("vec4 mc_Entity = damascium_blockOfFace();"), vertex);
			assertTrue(vertex.contains("damascium_behindItself()"), vertex);
			assertEquals(isWater, vertex.contains("farTint(iris_Color.rgb"), vertex);
			String fragment = shader.sources.get(Stage.FRAGMENT);
			assertFalse(fragment.contains("discard"), fragment);
			assertTrue(fragment.contains("uniform float near;"), "its depth is the one of the pack");
		}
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
