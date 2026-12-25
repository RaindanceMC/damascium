package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Inputs;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tells the programs of a pack where vertices come from: from the formats of Minecraft, or from the buffers of the terrain. */
final class Sources {
	/**
	 * The vertices themselves, to look at the other corners of a quad. The bindings below 9 belong to packs, those behind to the terrain.
	 */
	static final int VERTICES = 15;
	private static final int VERSION = 430;
	private static final Map<String, String> ATTRIBUTES = Map.of("Position", "iris_Position", "Color", "iris_Color", "UV0", "iris_UV0",
			"UV1", "iris_UV1", "UV2", "iris_UV2", "Normal", "iris_Normal");
	private static final String GAME = """
			in vec3 iris_Position; in vec4 iris_Color; in vec2 iris_UV0; in ivec2 iris_UV1; in ivec2 iris_UV2; in vec3 iris_Normal;
			uniform mat4 iris_ModelViewMat; uniform mat4 iris_ProjMat; uniform mat4 iris_TextureMat; uniform mat3 iris_NormalMat;
			uniform vec4 iris_ColorModulator; uniform vec3 iris_ChunkOffset; uniform sampler2D iris_overlay;
			vec4 iris_overlayColor(ivec2 at) { vec4 color = texelFetch(iris_overlay, at, 0); return vec4(color.rgb, 1.0 - color.a); }
			""";
	/** With the numbers of 32 bit words: of a vertex, up to the texture coordinates. */
	private static final String CORNERS = """
			layout(std430, binding = %d) readonly buffer iris_Vertices { uint iris_vertices[]; };
			uint iris_word(int corner, int at) { return iris_vertices[(gl_VertexID / 4 * 4 + corner) * %d + at]; }
			vec3 iris_place(int corner) { return uintBitsToFloat(uvec3(iris_word(corner, 0), iris_word(corner, 1), iris_word(corner, 2))); }
			vec2 iris_uv(int corner) { return uintBitsToFloat(uvec2(iris_word(corner, %3$d), iris_word(corner, %3$d + 1))); }
			vec3 iris_face() { return normalize(cross(iris_place(2) - iris_place(0), iris_place(3) - iris_place(1))); }
			vec4 iris_middle() { return vec4((iris_uv(0) + iris_uv(1) + iris_uv(2) + iris_uv(3)) * 0.25, 0, 1); }
			vec4 iris_tangent(vec3 normal) {
				vec3 way1 = iris_place(1) - iris_place(0);
				vec3 way2 = iris_place(2) - iris_place(0);
				vec2 uv1 = iris_uv(1) - iris_uv(0);
				vec2 uv2 = iris_uv(2) - iris_uv(0);
				float turn = uv1.x * uv2.y - uv2.x * uv1.y;
				turn = turn == 0.0 ? 1.0 : 1.0 / turn;
				vec3 tangent = turn * (uv2.y * way1 - uv1.y * way2);
				vec3 bitangent = turn * (uv1.x * way2 - uv2.x * way1);
				float size = dot(tangent, tangent);
				tangent = size == 0.0 ? tangent : tangent * inversesqrt(size);
				return vec4(tangent, dot(bitangent, cross(tangent, normal)) < 0.0 ? -1.0 : 1.0);
			}
			""";
	/** Only what {@link Sections} has seen has a mark. */
	private static final String MARKS = BlockMark.DECODE
			+ """
					uniform int iris_Marked;
					uint iris_mark() {
						return iris_Marked == 0 ? 0u : iris_word(0, 7) >> 24 | iris_word(1, 7) >> 24 << 8 | iris_word(2, 7) >> 24 << 16 | iris_word(3, 7) >> 24 << 24;
					}
					""";
	/** The elements of the formats of text and of terrain. */
	private static final List<String> TEXT = List.of("Position", "Color", "UV0", "UV2");
	private static final List<String> BLOCK = List.of("Position", "Color", "UV0", "UV2", "Normal");

	private Sources() {}

	/** The names that the elements of a vertex format have in the shaders, by their number. */
	static List<String> attributes(List<String> elements) {
		return elements.stream().map(ATTRIBUTES::get).toList();
	}

	/**
	 * For everything that Minecraft draws itself.
	 *
	 * @param elements the names of what a vertex consists of
	 * @param words how many 32 bit words that takes
	 * @param bright whether the light of the place does not count
	 */
	static Inputs game(List<String> elements, int words, boolean bright) {
		boolean isColored = elements.contains("Color");
		boolean isTextured = elements.contains("UV0");
		boolean hasOverlay = elements.contains("UV1");
		// Then the other corners of a quad say what its middle and its tangent are. A fan or a strip has no quads either, but nothing that
		// asks for tangents is drawn with these
		boolean hasCorners = isTextured && elements.getFirst().equals("Position");
		boolean isTerrain = elements.equals(BLOCK);
		String normal = normal(elements);
		var declarations = new StringBuilder(GAME);
		if (hasCorners) {
			declarations.append(CORNERS.formatted(VERTICES, words, wordOfTexture(elements)));
		}
		if (isTerrain) {
			declarations.append(MARKS);
		}
		String middle = isTextured ? "vec4(iris_UV0, 0, 1)" : "vec4(0.5, 0.5, 0, 1)";
		var inputs = new Inputs(VERSION, declarations.toString())
				.vertex("gl_Vertex", "vec3", "iris_Position + iris_ChunkOffset")
				.vertex("gl_Color", "vec4", isColored ? "iris_Color * iris_ColorModulator" : "iris_ColorModulator")
				.vertex("gl_Normal", "vec3", normal)
				.vertex("gl_MultiTexCoord0", "vec2", isTextured ? "iris_UV0" : "vec2(0.5)")
				.vertex("gl_MultiTexCoord1", "ivec2", elements.contains("UV2") && !bright ? "iris_UV2" : "ivec2(240)")
				.vertex("vaUV1", "ivec2", hasOverlay ? "iris_UV1" : "ivec2(0, 10)")
				.vertex("mc_Entity", "vec4",
						isTerrain ? "iris_Marked == 0 ? vec4(0, 0, 0, 1) : iris_blockOf(iris_mark())" : "vec4(0, 0, 0, 1)")
				.vertex("mc_midTexCoord", "vec4", hasCorners ? "iris_middle()" : middle)
				.vertex("at_tangent", "vec4", hasCorners ? "iris_tangent(" + normal + ")" : "vec4(1, 0, 0, 1)")
				.vertex("at_midBlock", "vec4",
						isTerrain ? "iris_Marked == 0 ? vec4(0) : iris_middleOf(iris_mark(), iris_Position)" : "vec4(0)")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelViewMat")
				.everywhere("gl_NormalMatrix", "mat3", "iris_NormalMat")
				.everywhere("gl_TextureMatrix[0]", "mat4", "iris_TextureMat")
				.pass("entityColor", "vec4", hasOverlay ? "iris_overlayColor(iris_UV1)" : "vec4(0)");
		projection(inputs);
		if (isColored) {
			inputs.pass(AlphaTest.VERTEX_ALPHA, "float", "iris_Color.a");
		}
		return inputs;
	}

	private static String normal(List<String> elements) {
		if (elements.contains("Normal")) {
			return "iris_Normal";
		}
		// Text is lit like the side of a block that it stands on
		return elements.equals(TEXT) ? "iris_face()" : "vec3(0, 1, 0)";
	}

	/** @return how many words of a vertex come before its texture coordinates: the position, and the color if it is not behind them */
	private static int wordOfTexture(List<String> elements) {
		int color = elements.indexOf("Color");
		return color >= 0 && color < elements.indexOf("UV0") ? 4 : 3;
	}

	/** What is the same for everything that is drawn. */
	private static void projection(Inputs inputs) {
		inputs.everywhere("gl_ProjectionMatrix", "mat4", "iris_ProjMat").everywhere("gl_TextureMatrix[1]", "mat4", Inputs.LIGHT_MATRIX)
				.everywhere("gl_TextureMatrix[2]", "mat4", Inputs.LIGHT_MATRIX);
	}

	/** @param text see {@link TerrainPasses.Inputs} */
	static Inputs terrain(String text) {
		// The names of the attributes have to be free for the pack, which gives them the types it likes
		String own = lines(text);
		for (var name : List.of("mc_Entity", "mc_midTexCoord", "at_tangent", "at_midBlock")) {
			own = own.replaceAll("\\b" + name + "\\b", "iris_" + name);
		}
		var inputs = new Inputs(VERSION,
				"uniform mat4 iris_ModelViewMat; uniform mat4 iris_ProjMat; uniform mat3 iris_NormalMat; uniform vec4 iris_ColorModulator;\n"
						+ BlockMark.DECODE + own)
				.vertex("gl_Vertex", "vec3", "iris_Position")
				.vertex("gl_Color", "vec4", "iris_Color * iris_ColorModulator")
				.vertex("gl_Normal", "vec3", "iris_Normal")
				.vertex("gl_MultiTexCoord0", "vec2", "iris_UV0")
				.vertex("gl_MultiTexCoord1", "ivec2", "iris_UV2")
				.vertex("mc_Entity", "vec4", "iris_mc_Entity")
				.vertex("mc_midTexCoord", "vec4", "iris_mc_midTexCoord")
				.vertex("at_tangent", "vec4", "iris_at_tangent")
				.vertex("at_midBlock", "vec4", "iris_at_midBlock")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelViewMat")
				.everywhere("gl_NormalMatrix", "mat3", "iris_NormalMat")
				.pass("entityColor", "vec4", "vec4(0)")
				.main("damascium_inputs(); iris_main(); damascium_outputs();")
				.manyCorners();
		projection(inputs);
		return inputs;
	}

	/**
	 * Follows #define without a value, #ifdef, #ifndef, #else and #endif, which the inputs of a program cannot have, and leaves out
	 * comments.
	 */
	static String lines(String text) {
		Set<String> defined = new HashSet<>();
		// Whether what stands in each of the conditions around a line counts
		var open = new ArrayDeque<Boolean>();
		var result = new StringBuilder();
		for (String line : text.split("\n")) {
			String[] words = line.trim().split("\\s+");
			switch (words[0]) {
				case "#ifdef" -> open.push(defined.contains(words[1]));
				case "#ifndef" -> open.push(!defined.contains(words[1]));
				case "#else" -> open.push(!open.pop());
				case "#endif" -> open.pop();
				case "#define" -> {
					if (!open.contains(false)) {
						defined.add(name(words, line));
					}
				}
				default -> {
					if (words[0].startsWith("#")) {
						throw new IllegalArgumentException("Nothing follows this: " + line);
					}
					if (!open.contains(false)) {
						int comment = line.indexOf("//");
						result.append(comment < 0 ? line : line.substring(0, comment)).append('\n');
					}
				}
			}
		}
		return result.toString();
	}

	/** @param words those of a line that defines something */
	private static String name(String[] words, String line) {
		if (words.length > 2 || words[1].contains("(")) {
			throw new IllegalArgumentException("Nothing puts in what this stands for: " + line);
		}
		return words[1];
	}
}
