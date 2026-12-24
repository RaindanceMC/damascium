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

	@TempDir
	Path folder;

	@BeforeEach
	void needsGlslang() {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
	}

	private Shader translate(ProgramId id, Inputs inputs) throws Exception {
		var shaders = Files.createDirectories(folder.resolve("shaders"));
		Files.writeString(shaders.resolve(id.file + ".vsh"), VERTEX);
		Files.writeString(shaders.resolve(id.file + ".fsh"), FRAGMENT);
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
