// What stands for a name follows Iris (pipeline.transform, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What packs may use without declaring it, and what stands for it if {@link Inputs} do not say anything else: the attributes and matrices
 * of old OpenGL, and the names that the game gives them.
 */
final class LegacyValues {
	/** Attributes, which only exist in the vertex shader. */
	private static final Map<String, Inputs.Value> ATTRIBUTES = new HashMap<>();
	private static final Map<String, Inputs.Value> UNIFORMS = new HashMap<>();
	/** The types that packs expect behind the names of the game, declared or not. */
	private static final Map<String, String> TYPES = new HashMap<>(
			Map.of("vaPosition", "vec3", "vaColor", "vec4", "vaNormal", "vec3", "vaUV0", "vec2", "vaUV1", "vec2", "vaUV2", "vec2"));

	/** Noble asks newer versions of Distant Horizons for textures. */
	private static final Map<String, List<Token>> DECLARATIONS = Map.of(
			"dh_hasTexture", Lexer.list("bool dh_hasTexture() { return false; }"),
			"dh_sampleTexture", Lexer.list("vec4 dh_sampleTexture() { return vec4(0); }"),
			Haze.REACH, Lexer.list("uniform float " + Haze.REACH + ";"), Haze.START, Lexer.list("uniform float " + Haze.START + ";"));

	static {
		putTyped(ATTRIBUTES, "gl_Vertex", "vec4", "vec4(0, 0, 0, 1)");
		putTyped(ATTRIBUTES, "gl_Normal", "vec3", "vec3(0, 0, 1)");
		putTyped(ATTRIBUTES, "gl_Color", "vec4", "vec4(1)");
		putTyped(ATTRIBUTES, "gl_SecondaryColor", "vec4", "vec4(0, 0, 0, 1)");
		putTyped(ATTRIBUTES, "gl_FogCoord", "float", "0.0");
		for (int i = 0; i < 8; i++) {
			// Since Minecraft 1.15 the third is the second, before that the fourth was the middle of the sprite
			putTyped(ATTRIBUTES, "gl_MultiTexCoord" + i, "vec4", i == 2 ? "gl_MultiTexCoord1" : "vec4(0, 0, 0, 1)");
			putTyped(UNIFORMS, "gl_TextureMatrix[" + i + "]", "mat4", "mat4(1)");
		}
		// Programs for Distant Horizons, 0 is a block that nobody knows
		putTyped(ATTRIBUTES, "dhMaterialId", "int", "0");
		put(ATTRIBUTES, "vaPosition", "vec4", "gl_Vertex");
		put(ATTRIBUTES, "vaColor", "vec4", "gl_Color");
		put(ATTRIBUTES, "vaNormal", "vec3", "gl_Normal");
		put(ATTRIBUTES, "vaUV0", "vec4", "gl_MultiTexCoord0");
		put(ATTRIBUTES, "vaUV1", "ivec2", "ivec2(0, 10)");
		put(ATTRIBUTES, "vaUV2", "vec4", "gl_MultiTexCoord1");
		putMatrix("ModelView", "mat4(1)");
		putMatrix("Projection", "mat4(1)");
		putMatrix("ModelViewProjection", "gl_ProjectionMatrix * gl_ModelViewMatrix");
		putTyped(UNIFORMS, "gl_NormalMatrix", "mat3", "mat3(transpose(inverse(gl_ModelViewMatrix)))");
		put(UNIFORMS, "modelViewMatrix", "mat4", "gl_ModelViewMatrix");
		put(UNIFORMS, "modelViewMatrixInverse", "mat4", "gl_ModelViewMatrixInverse");
		put(UNIFORMS, "projectionMatrix", "mat4", "gl_ProjectionMatrix");
		put(UNIFORMS, "projectionMatrixInverse", "mat4", "gl_ProjectionMatrixInverse");
		put(UNIFORMS, "normalMatrix", "mat3", "gl_NormalMatrix");
		put(UNIFORMS, "textureMatrix", "mat4", "gl_TextureMatrix[0]");
		put(UNIFORMS, "chunkOffset", "vec3", "vec3(0)");
	}

	private LegacyValues() {}

	private static void put(Map<String, Inputs.Value> values, String name, String type, String expression) {
		values.put(name, new Inputs.Value(type, expression));
	}

	/** For names whose type stays the same even if the {@link Inputs} calculate them in another one. */
	private static void putTyped(Map<String, Inputs.Value> values, String name, String type, String expression) {
		put(values, name, type, expression);
		TYPES.put(name, type);
	}

	private static void putMatrix(String matrix, String expression) {
		String name = "gl_" + matrix + "Matrix";
		putTyped(UNIFORMS, name, "mat4", expression);
		putTyped(UNIFORMS, name + "Inverse", "mat4", "inverse(" + name + ")");
		putTyped(UNIFORMS, name + "Transpose", "mat4", "transpose(" + name + ")");
		putTyped(UNIFORMS, name + "InverseTranspose", "mat4", "transpose(" + name + "Inverse)");
	}

	/** Or null. */
	static Inputs.Value attribute(String name) {
		return ATTRIBUTES.get(name);
	}

	/** For all stages, or null. */
	static Inputs.Value uniform(String name) {
		return UNIFORMS.get(name);
	}

	/** The type that a pack counts on, no matter in which one the value is calculated. */
	static String type(String name, Inputs.Value value) {
		return TYPES.getOrDefault(name, value.type());
	}

	/** The whole function or uniform, or null. */
	static List<Token> declaration(String name) {
		return DECLARATIONS.get(name);
	}
}
