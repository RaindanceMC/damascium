package de.raindancer118.damascium.batch;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites a vertex shader for entities so that it works out its vertices itself, from a cube that stays on the graphics card and the pose
 * of the body part. Everything else in the shader stays, also if it comes from a resource pack.
 *
 * <p>The numbers have to be the ones that Minecraft would have written, to the last bit. Lemma 4 of docs/PROOF.md.
 */
final class VertexPulling {
	/** Four corners with place and texture coordinates, and the side: axis * 2, plus 1 if it faces the other way. */
	static final int QUAD_INTS = 21;
	/** Three rows of the pose, three packed normals, colour, overlay, light, and where the texture lies in its atlas. */
	static final int PART_INTS = 22;
	/** The first of them: the rows and the normals. */
	static final int POSE_INTS = 15;

	private static final Pattern VERSION = Pattern.compile("(?m)^\\s*#version\\s+(\\d+).*$");
	private static final Pattern INPUT = Pattern.compile("(?m)^[ \\t]*in[ \\t]+(\\w+)[ \\t]+(\\w+)[ \\t]*;");
	private static final Pattern ANY_INPUT = Pattern.compile("(?m)^[^/\\n]*\\bin\\s+\\w+\\s+\\w+\\s*(\\[.*])?;");
	private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void\\s*)?\\)");
	/** The inputs that an entity has, and their types. */
	private static final Map<String, String> TYPES = Map.of("Position", "vec3", "Color", "vec4", "UV0", "vec2", "UV1", "ivec2", "UV2",
			"ivec2", "Normal", "vec3");
	/** What takes their place. The numbers after damascium_part are places within {@link #PART_INTS}. */
	private static final Map<String, String> VALUES = Map.of(
			"Position", "damascium_place()",
			"Color", "unpackUnorm4x8(damascium_parts[damascium_part + 15u])",
			"UV0", "damascium_texture()",
			"UV1", "damascium_pair(damascium_parts[damascium_part + 16u])",
			"UV2", "damascium_pair(damascium_parts[damascium_part + 17u])",
			"Normal", "damascium_normal()");
	/** Goes in front of the shader, with {@code STEP} replaced by one step of a sum. */
	private static final String FETCH = """
			layout(std430, binding = 0) readonly buffer DamasciumCubes { uint damascium_cubes[]; };
			layout(std430, binding = 1) readonly buffer DamasciumParts { uint damascium_parts[]; };
			layout(std430, binding = 2) readonly buffer DamasciumFaces { uvec2 damascium_faces[]; };
			uint damascium_part;
			uint damascium_face;
			uint damascium_corner;
			float damascium_step(float a, float b, float c) {
				precise float sum = STEP;
				return sum;
			}
			float damascium_row(uint row, vec3 at) {
				uint first = damascium_part + row * 4u;
				vec4 of = uintBitsToFloat(uvec4(damascium_parts[first], damascium_parts[first + 1u], damascium_parts[first + 2u], damascium_parts[first + 3u]));
				return damascium_step(of.x, at.x, damascium_step(of.y, at.y, damascium_step(of.z, at.z, of.w)));
			}
			vec3 damascium_place() {
				vec3 at = uintBitsToFloat(uvec3(damascium_cubes[damascium_corner], damascium_cubes[damascium_corner + 1u], damascium_cubes[damascium_corner + 2u]));
				return vec3(damascium_row(0u, at), damascium_row(1u, at), damascium_row(2u, at));
			}
			vec2 damascium_texture() {
				vec2 at = uintBitsToFloat(uvec2(damascium_cubes[damascium_corner + 3u], damascium_cubes[damascium_corner + 4u]));
				vec4 atlas = uintBitsToFloat(uvec4(damascium_parts[damascium_part + 18u], damascium_parts[damascium_part + 19u], damascium_parts[damascium_part + 20u], damascium_parts[damascium_part + 21u]));
				precise vec2 moved = atlas.xy + atlas.zw * at;
				return moved;
			}
			vec3 damascium_normal() {
				uint side = damascium_cubes[damascium_face + 20u];
				vec3 normal = unpackSnorm4x8(damascium_parts[damascium_part + 12u + (side >> 1)]).xyz;
				return (side & 1u) == 0u ? normal : -normal;
			}
			ivec2 damascium_pair(uint both) {
				return ivec2(bitfieldExtract(int(both), 0, 16), int(both) >> 16);
			}
			""";

	private VertexPulling() {}

	/**
	 * @param fma whether JOML adds up without rounding in between, see its {@code Math.fma}
	 * @return null for a shader that needs more than the vertices of an entity have
	 */
	static String rewrite(String source, boolean fma) {
		var version = VERSION.matcher(source);
		var main = MAIN.matcher(source);
		if (!version.find() || !main.find() || main.find()) {
			return null;
		}
		var values = new StringBuilder();
		for (var input : INPUT.matcher(source).results().toList()) {
			var name = input.group(2);
			boolean isUsed = Pattern.compile("\\b" + name + "\\b").matcher(source).results().count() > 1;
			if (!isUsed) {
				continue;
			}
			var value = VALUES.get(name);
			if (name.matches("UV[12]") && input.group(1).equals("vec2")) {
				// Minecraft's shader for armour does that. The numbers it gets are undefined anyway, but it has to compile.
				value = "vec2(" + value + ")";
			} else if (!input.group(1).equals(TYPES.get(name))) {
				return null;
			}
			values.append('\t').append(name).append(" = ").append(value).append(";\n");
		}
		var text = INPUT.matcher(source).replaceAll("$1 $2;");
		if (ANY_INPUT.matcher(text).find()) {
			return null;
		}
		text = MAIN.matcher(text).replaceFirst("void damascium_main()");
		// The first version with storage buffers
		int number = Math.max(430, Integer.parseInt(version.group(1)));
		text = VERSION.matcher(text).replaceFirst(
				Matcher.quoteReplacement("#version " + number + "\n" + FETCH.replace("STEP", fma ? "fma(a, b, c)" : "a * b + c")));
		return text + """

				void main() {
					uvec2 face = damascium_faces[gl_VertexID >> 2];
					damascium_part = face.x * %du;
					damascium_face = face.y * %du;
					damascium_corner = damascium_face + uint(gl_VertexID & 3) * 5u;
				%s	damascium_main();
				}
				""".formatted(PART_INTS, QUAD_INTS, values);
	}
}
