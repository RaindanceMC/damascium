package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Where the shaders of a pack get their vertices, matrices and per object values from. The pack asks for gl_Vertex, mc_Entity or
 * entityColor, this says what stands there instead. Only what a program really uses ends up in it.
 *
 * <pre> new Inputs(430, """ layout(std430, binding = 3) readonly buffer iris_Vertices { uvec4 iris_vertices[]; }; uniform mat4
 * iris_ModelView; uvec4 iris_raw = iris_vertices[gl_VertexID]; """) .vertex("gl_Vertex", "vec3", "unpack(iris_raw.xy)")
 * .vertex("mc_Entity", "int", "int(iris_raw.w >> 16)") .everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelView") .pass("entityId", "int",
 * "iris_ids[gl_DrawID]") </pre>
 *
 * <p>All own names have to begin with "iris_", because no pack may use these. Taken are iris_main, iris_FrontColor, iris_BackColor,
 * iris_TexCoord, iris_Fog..., iris_FragData... and iris_pass....
 *
 * <p>The names of new packs (vaPosition, vaColor, vaUV0, vaUV2, vaNormal, modelViewMatrix, ...) follow from the ones with gl_ unless they
 * are given as well. A value whose type differs from the one in the pack is converted.
 */
public final class Inputs {
	/** What a vertex of the game can hold besides its position. */
	public enum Attribute { COLOR, TEXTURE, OVERLAY, LIGHT, NORMAL, ENTITY }

	/** GLSL that calculates something, already split into tokens because every program uses it. */
	record Value(String type, String expression, Token[] tokens) {
		Value(String type, String expression) {
			this(type, expression, Lexer.tokens(expression));
		}
	}

	/** For gl_TextureMatrix[1], from 0..240 to the middle of the pixels of the light map. */
	public static final String LIGHT_MATRIX = "mat4(vec4(0.00390625, 0, 0, 0), vec4(0, 0.00390625, 0, 0), vec4(0, 0, 0.00390625, 0), "
			+ "vec4(0.03125, 0.03125, 0.03125, 1))";

	private static final String GAME = """
			in vec3 iris_Position; in vec4 iris_Color; in vec2 iris_UV0; in ivec2 iris_UV1; in ivec2 iris_UV2; in vec3 iris_Normal; in ivec3 iris_Entity;
			uniform mat4 iris_ModelViewMat; uniform mat4 iris_ModelViewMatInverse; uniform mat4 iris_ProjMat; uniform mat4 iris_ProjMatInverse;
			uniform mat4 iris_TextureMat; uniform mat3 iris_NormalMat; uniform vec4 iris_ColorModulator; uniform vec3 iris_ChunkOffset;
			uniform sampler2D iris_overlay;
			mat4 iris_modelView = mat4(iris_ModelViewMat[0], iris_ModelViewMat[1], iris_ModelViewMat[2], iris_ModelViewMat * vec4(iris_ChunkOffset, 1));
			// Some packs ignore the alpha, so nothing may be left of the color without a hit
			vec4 iris_tint(vec4 overlay) { return vec4(overlay.a == 1.0 ? vec3(0) : overlay.rgb, 1.0 - overlay.a); }
			""";

	/** The lowest version of GLSL that the declarations need. */
	final int version;
	final List<Item> declarations;
	/** See {@link #vertex(String, String, String)}. */
	final Map<String, Value> vertex = new HashMap<>();
	/** See {@link #everywhere(String, String, String)}. */
	final Map<String, Value> everywhere = new HashMap<>();
	/** See {@link #pass}. */
	final Map<String, Value> passed = new HashMap<>();
	/** Those of them that every pixel gets between the corners. */
	final Set<String> blended = new HashSet<>();
	/** Attributes that stay what they are in the pack. */
	final Set<String> kept = new HashSet<>();
	/** See {@link #main(String)}, null if the main() of the pack just runs once. */
	Token[] main;
	/** See {@link #forPixels(String)}. */
	final Set<String> forPixels = new HashSet<>();
	/** See {@link #depthFirst()}. */
	boolean depthFirst;
	/** See {@link #changing}. */
	Predicate<String> changing = name -> true;
	/** See {@link #manyCorners()}. */
	boolean manyCorners;
	/** See {@link #hiddenIf}, null if every color counts. */
	String hidden;
	/** See {@link #leftOutIf}, null if no pixel is. */
	String leftOut;
	/** See {@link #finish}, null if the first color is right as it is. */
	String finish;
	/** See {@link #tint}, null if all pixels of a face have the colors of its corners. */
	String tinted;
	/** See {@link #scaleReflections}, null if they are right as they are. */
	String reflected;
	/** See {@link #neverEmpty}, null if there may be nothing in any depth. */
	String neverEmpty;
	/** See {@link #leaveOut}, null if the pack does nothing that has to be left out. */
	Token[] unwanted;
	/** Instead of this for programs that widen lines themselves, or null. */
	Inputs unwidened;

	/**
	 * @param version the lowest version of GLSL that the declarations need
	 * @param declarations GLSL for the top of every stage. A variable may be calculated right there, it does not need to be constant.
	 */
	public Inputs(int version, String declarations) {
		this.version = version;
		this.declarations = new ArrayList<>(Item.parse(List.of(Lexer.tokens(declarations)), "the declarations of the inputs"));
	}

	/** @param more GLSL like that for the constructor, for what is said later on */
	Inputs declare(String more) {
		declarations.addAll(Item.parse(List.of(Lexer.tokens(more)), "the declarations of the inputs"));
		return this;
	}

	/** @param function of the declarations that only {@link PerPixel} calls, so it stays in the vertex shader */
	Inputs forPixels(String function) {
		forPixels.add(function);
		return this;
	}

	/** For attributes, they only exist in the vertex shader: gl_Vertex, gl_Color, mc_Entity, at_tangent and so on. */
	public Inputs vertex(String name, String type, String expression) {
		vertex.put(name, new Value(type, expression));
		return this;
	}

	/** An attribute of the pack like mc_Entity that stays an "in" with the type that the pack gives it. */
	public Inputs keep(String name) {
		kept.add(name);
		return this;
	}

	/** For matrices ("gl_TextureMatrix[1]" is one name) and uniforms like centerDepthSmooth, may only use uniforms itself. */
	public Inputs everywhere(String name, String type, String expression) {
		everywhere.put(name, new Value(type, expression));
		return this;
	}

	/**
	 * For uniforms that belong to an object, like entityColor. The vertex shader calculates them and hands them on, so that many objects
	 * fit into one draw call.
	 */
	public Inputs pass(String name, String type, String expression) {
		passed.put(name, new Value(type, expression));
		return this;
	}

	/** Like {@link #pass}, but what changes from corner to corner. Not for programs with a geometry shader, that gets the first one. */
	public Inputs blend(String name, String type, String expression) {
		blended.add(name);
		return pass(name, type, expression);
	}

	/** @param color GLSL for another color, with %s for the first one that the pack writes with its alpha */
	public Inputs finish(String color) {
		finish = color;
		return this;
	}

	/**
	 * For a color that is not the same in all of a face, or changes other than from corner to corner. Without effect if the pack hides what
	 * it does with the color, or has a geometry shader.
	 *
	 * @param color GLSL for the color of a pixel, with %s for the one that the pack got from the corners. That is a vec3 or a vec4
	 */
	public Inputs tint(String color) {
		tinted = color;
		return this;
	}

	/** @param part GLSL for how much of a color a reflection covers, with %s for what the pack wants. That is a float or a vec3 */
	public Inputs scaleReflections(String part) {
		reflected = part;
		return this;
	}

	/** @param depth a sampler that says "very far away" to the fragment shader where there is nothing at all */
	public Inputs neverEmpty(String depth) {
		neverEmpty = depth;
		return this;
	}

	/** @param statement what the fragment shader of the pack must not do, with its semicolon */
	public Inputs leaveOut(String statement) {
		unwanted = Lexer.tokens(statement);
		return this;
	}

	/**
	 * For what is drawn twice: only its depth with {@link Shader#depthOnly}, then its colors where the depth is the same. Both programs
	 * calculate exactly the same positions.
	 */
	public Inputs depthFirst() {
		depthFirst = true;
		return this;
	}

	/**
	 * Which pictures are drawn into between the depth and the colors of {@link #depthFirst}, or by these. All of them if nobody says it.
	 * Who looks at one of them would see something else.
	 *
	 * @param pictures gets the name of a sampler, see {@link Pictures#changedBy}
	 */
	public Inputs changing(Predicate<String> pictures) {
		changing = pictures;
		return this;
	}

	/** For triangles that often are as small as a pixel. Then a pixel finds itself what is the same for all corners. */
	public Inputs manyCorners() {
		manyCorners = true;
		return this;
	}

	/**
	 * For what something else will cover. The pack still decides there which pixels it throws away and how deep they are, only its colors
	 * are lost, and the driver leaves out what was only needed for them.
	 *
	 * @param condition GLSL for the fragment shader that is true where nobody will see the colors. It has to be the same for the four
	 * pixels that the graphics card works on together, because they tell each other how large a texture appears.
	 */
	public Inputs hiddenIf(String condition) {
		hidden = condition;
		return this;
	}

	/**
	 * @param condition GLSL for the fragment shader that is true for pixels which do not belong to the face, like the holes of a texture
	 */
	public Inputs leftOutIf(String condition) {
		leftOut = condition;
		return this;
	}

	/** GLSL for main() of the vertex shader that calls the pack with "iris_main();", more than once for the corners of a line. */
	public Inputs main(String code) {
		main = Lexer.tokens(code);
		return this;
	}

	/**
	 * For everything that fills the screen: four vertices without any attributes, drawn as a GL_TRIANGLE_STRIP. The sampler
	 * iris_centerDepthSmooth has to hold a single pixel with the depth.
	 */
	public static Inputs screen() {
		return new Inputs(330, """
				uniform sampler2D iris_centerDepthSmooth;
				vec2 iris_corner = vec2(gl_VertexID & 1, gl_VertexID >> 1);
				""")
				.vertex("gl_Vertex", "vec2", "iris_corner")
				.vertex("gl_MultiTexCoord0", "vec2", "iris_corner")
				.everywhere("gl_ProjectionMatrix", "mat4", "mat4(2, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, -1, -1, 0, 1)")
				.everywhere("centerDepthSmooth", "float", "texture(iris_centerDepthSmooth, vec2(0.5)).r");
	}

	/**
	 * For the vertex formats of the game. Only what a program uses is declared.
	 *
	 * <pre> in vec3 iris_Position, vec4 iris_Color, vec2 iris_UV0, ivec2 iris_UV1 (overlay), ivec2 iris_UV2 (light), vec3 iris_Normal,
	 * ivec3 iris_Entity (entityId, blockEntityId, currentRenderedItemId) uniform mat4 iris_ModelViewMat, iris_ModelViewMatInverse,
	 * iris_ProjMat, iris_ProjMatInverse, iris_TextureMat, mat3 iris_NormalMat, vec4 iris_ColorModulator, vec3 iris_ChunkOffset, sampler2D
	 * iris_overlay, float iris_FogStart, iris_FogEnd, iris_FogDensity, vec4 iris_FogColor </pre> What the format does not have is white, 0,
	 * fully lit or points to (0, 0, 1), and without ENTITY the ids stay uniforms. mc_Entity, mc_midTexCoord, at_tangent and at_midBlock
	 * stay attributes with the type of the pack.
	 */
	public static Inputs game(Set<Attribute> format) {
		return new Inputs(330, GAME).format(format);
	}

	/**
	 * For the lines of the game, with position, color and normal. If the pack does not widen them itself, this does it with the uniforms
	 * vec2 iris_ScreenSize and float iris_LineWidth.
	 */
	public static Inputs lines() {
		var format = EnumSet.of(Attribute.COLOR, Attribute.NORMAL);
		var inputs = new Inputs(330, GAME + """
				uniform vec2 iris_ScreenSize; uniform float iris_LineWidth;
				vec3 iris_offset = vec3(0);
				void iris_widen(vec4 start, vec4 end) {
					vec3 from = start.xyz / start.w;
					vec2 direction = normalize((end.xy / end.w - from.xy) * iris_ScreenSize);
					vec2 side = vec2(-direction.y, direction.x) * iris_LineWidth / iris_ScreenSize;
					side *= (side.x < 0.0) == (gl_VertexID % 2 == 0) ? -1.0 : 1.0;
					gl_Position = vec4((from + vec3(side, 0)) * start.w, start.w);
				}
				""").format(format)
				.vertex("gl_Vertex", "vec3", "iris_Position + iris_offset")
				.vertex("gl_Normal", "vec3", "vec3(0, 0, 1)")
				// A bit closer, so that they do not fight with the block behind them
				.everywhere("gl_ModelViewMatrix", "mat4", "mat4(mat3(255.0 / 256.0)) * iris_modelView")
				.main("iris_offset = iris_Normal; iris_main(); vec4 iris_end = gl_Position; iris_offset = vec3(0); iris_main(); iris_widen(gl_Position, iris_end);");
		inputs.unwidened = game(format);
		return inputs;
	}

	private Inputs format(Set<Attribute> format) {
		if (format.contains(Attribute.OVERLAY)) {
			vertex("vaUV1", "ivec2", "iris_UV1").pass("entityColor", "vec4", "iris_tint(texelFetch(iris_overlay, iris_UV1, 0))");
		}
		if (format.contains(Attribute.ENTITY)) {
			pass("entityId", "int", "iris_Entity.x").pass("blockEntityId", "int", "iris_Entity.y").pass("currentRenderedItemId", "int",
					"iris_Entity.z");
		}
		if (format.contains(Attribute.COLOR)) {
			pass(AlphaTest.VERTEX_ALPHA, "float", "iris_Color.a");
		}
		kept.addAll(List.of("mc_Entity", "mc_midTexCoord", "at_tangent", "at_midBlock"));
		return vertex("gl_Vertex", "vec3", "iris_Position")
				.vertex("gl_Color", "vec4", format.contains(Attribute.COLOR) ? "iris_Color * iris_ColorModulator" : "iris_ColorModulator")
				.vertex("gl_Normal", "vec3", format.contains(Attribute.NORMAL) ? "iris_Normal" : "vec3(0, 0, 1)")
				.vertex("gl_MultiTexCoord0", "vec2", format.contains(Attribute.TEXTURE) ? "iris_UV0" : "vec2(0.5)")
				.vertex("gl_MultiTexCoord1", "ivec2", format.contains(Attribute.LIGHT) ? "iris_UV2" : "ivec2(240)")
				.everywhere("chunkOffset", "vec3", "iris_ChunkOffset")
				.everywhere("modelViewMatrix", "mat4", "iris_ModelViewMat")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_modelView")
				.everywhere("gl_ModelViewMatrixInverse", "mat4", "iris_ModelViewMatInverse")
				.everywhere("gl_ProjectionMatrix", "mat4", "iris_ProjMat")
				.everywhere("gl_ProjectionMatrixInverse", "mat4", "iris_ProjMatInverse")
				.everywhere("gl_NormalMatrix", "mat3", "iris_NormalMat")
				.everywhere("gl_TextureMatrix[0]", "mat4", "iris_TextureMat")
				.everywhere("gl_TextureMatrix[1]", "mat4", LIGHT_MATRIX)
				.everywhere("gl_TextureMatrix[2]", "mat4", LIGHT_MATRIX);
	}
}
