package de.raindancer118.damascium.lod;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a pack's LOD terrain shader into two: one that only records which face covers a pixel, and one that runs the pack's own lighting
 * once per pixel from that record. Works on the text Iris hands to the driver, where includes and defines are already resolved. Anything
 * unfamiliar yields an empty result and the pack renders as before.
 *
 * @param fadingFragment like geometryFragment, for sections in which the pack still discards some pixels
 * @param hiddenUntil fraction of the vanilla render distance up to which the pack discards every LOD pixel
 * @param solidFrom fraction of the vanilla render distance from which the pack never discards a LOD pixel
 * @param waits true if the lighting reads nothing that changes while vanilla terrain is drawn
 */
public record ShaderSplit(String geometryVertex, String geometryFragment, String fadingFragment, String lightVertex, String lightFragment,
		float hiddenUntil, float solidFrom, boolean waits) {
	private static final String POSITION = "vec4 position = gbufferModelViewInverse * iris_ModelViewMatrix * getVertexPosition();\n"
			+ "gl_Position = dhProjection * gbufferModelView * position;\n";
	private static final String JITTER = "gl_Position.xy = TAAJitter(gl_Position.xy, gl_Position.w);\n";
	private static final Pattern FADE = Pattern.compile("smoothstep\\(far \\* ([\\d.]+)f, far \\* ([\\d.]+)f, lengthCylinder\\);");
	private static final Pattern INPUT = Pattern.compile("(?m)^(?:flat )?in \\w+ [^;]+;$");
	private static final Pattern DEPENDS_ON_NEIGHBOURS = Pattern
			.compile("\\b(dFdx|dFdy|fwidth|gl_FragDepth|gl_FrontFacing|gl_PrimitiveID|texture)\\b");
	private static final Pattern WHOLE_FRAG_COORD = Pattern.compile("gl_FragCoord(?!\\.(xy|x|y|z)\\b)");

	private static final Pattern SCREEN_TEXTURE = Pattern
			.compile("uniform \\w*sampler\\w* ((?:colortex|gaux|depthtex|dhDepthTex|gcolor|gdepth|gnormal|composite)\\w*);");

	private static final String GEOMETRY_INTERFACE = """
			in vec4 damascium_color;
			in vec2 damascium_light;
			flat in uvec2 damascium_face;
			layout(location = 0) out uvec4 damascium_record;
			""";

	private static final String WRITE_RECORD = """
			uvec4 damasciumColor = uvec4(clamp(damascium_color, 0.0, 1.0) * vec4(vec3(65535.0), 255.0) + 0.5);
			uvec2 damasciumLight = uvec2(clamp(damascium_light, 0.0, 1.0) * 16383.0 + 0.5);
			damascium_record = uvec4(damasciumColor.r | damasciumColor.g << 16, damasciumColor.b | damasciumColor.a << 16 | (damascium_face.x & 255u) << 24,
			damasciumLight.x | damasciumLight.y << 14 | damascium_face.x >> 8 << 28, damascium_face.y);
			}
			""";

	private static final String GEOMETRY_FRAGMENT = "#version 330 core\n" + GEOMETRY_INTERFACE + "void main() {\n" + WRITE_RECORD;
	private static final String MAIN = "\nvoid main() {\n";
	private static final String OUTPUT = "layout(location = 0) out vec4 iris_FragData0;\n";
	private static final Pattern DISCARD = Pattern.compile("(?m)^if \\(.*\\) discard;\\n");

	private static final String RECORD_OUTPUTS = "out vec4 damascium_color;\nout vec2 damascium_light;\nflat out uvec2 damascium_face;\n";

	/** The plane pins one coordinate of the position exactly, which packs need to pick a cell of their noise texture. */
	private static final String RECORD = """
			damascium_color = glColor;
			damascium_light = lmCoord;
			damascium_face = uvec2(irisExtra.x | (irisExtra.y | 8u) << 8, floatBitsToUint(playerPos[irisExtra.y < 2u ? 1 : irisExtra.y < 4u ? 2 : 0]));
			""";

	private static final String READ_BACK = """
			uniform usampler2D damascium_record;
			uniform sampler2D damascium_depth;
			uniform sampler2D damascium_vanilla;
			flat in vec2 damascium_jitter;
			uvec4 damasciumFace = texelFetch(damascium_record, ivec2(gl_FragCoord.xy), 0);
			float damasciumDepth = texelFetch(damascium_depth, ivec2(gl_FragCoord.xy), 0).r;
			int damasciumNormal = int(damasciumFace.z >> 28 & 7u);
			const vec3 damasciumNormals[8] = vec3[](vec3(0,-1,0), vec3(0,1,0), vec3(0,0,-1), vec3(0,0,1), vec3(-1,0,0), vec3(1,0,0), vec3(0,1,0), vec3(0,1,0));
			vec3 damasciumPosition() {
			vec2 ndc = gl_FragCoord.xy / vec2(textureSize(damascium_depth, 0)) * 2.0 - 1.0 - damascium_jitter;
			vec4 view = dhProjectionInverse * vec4(ndc, damasciumDepth * 2.0 - 1.0, 1.0);
			vec3 ray = mat3(gbufferModelViewInverse) * (view.xyz / view.w);
			vec3 eye = gbufferModelViewInverse[3].xyz;
			int axis = damasciumNormal < 2 ? 1 : damasciumNormal < 4 ? 2 : 0;
			float plane = uintBitsToFloat(damasciumFace.w);
			float t = (plane - eye[axis]) / ray[axis];
			if (!(abs(t - 1.0) < 0.001)) t = 1.0;
			vec3 position = eye + ray * t;
			position[axis] = plane;
			return position;
			}
			""";

	public static Optional<ShaderSplit> of(String vertex, String fragment) {
		Matcher fade = FADE.matcher(fragment);
		if (!keepsPositions(vertex) || !fade.find() || count(fragment, "discard;") != 1 || count(fragment, " out vec4 ") != 1
				|| DEPENDS_ON_NEIGHBOURS.matcher(fragment).find() || WHOLE_FRAG_COORD.matcher(fragment).find()
				|| !vertex.contains("playerPos = position.xyz;\n") || !vertex.contains("glColor = _vert_color;\n")
				|| !vertex.contains("normal = normalize(iris_NormalMatrix * _vert_normal);\n")
				|| !fragment.contains("uniform mat4 dhProjectionInverse;") || !fragment.contains("uniform mat4 gbufferModelViewInverse;")
				|| !fragment.contains("uniform mat3 iris_NormalMatrix;")) {
			return Optional.empty();
		}
		int main = fragment.indexOf(MAIN);
		var discard = DISCARD.matcher(fragment);
		if (main < 0 || !fragment.contains(OUTPUT) || !discard.find(main)) {
			return Optional.empty();
		}
		String decision = fragment.substring(main, discard.end());
		if (count(decision, "{") != count(decision, "}") + 1) {
			return Optional.empty();
		}
		String fading = fragment.substring(0, main).replace(OUTPUT, GEOMETRY_INTERFACE + "vec4 iris_FragData0;\n") + decision
				+ WRITE_RECORD;
		String light = (fragment.substring(0, discard.start()) + fragment.substring(discard.end())).replace("gl_FragCoord.z",
				"damasciumDepth");
		int before = light.length();
		light = light
				.replace("\nflat in int mat;\n", "\nint mat = int(damasciumFace.y >> 24);\n")
				.replace("\nin vec2 lmCoord;\n",
						"\nvec2 lmCoord = vec2(damasciumFace.z & 16383u, damasciumFace.z >> 14 & 16383u) / 16383.0;\n")
				.replace("\nin vec3 normal;\n", "\nvec3 normal = normalize(iris_NormalMatrix * damasciumNormals[damasciumNormal]);\n")
				.replace("\nin vec3 playerPos;\n", "\nvec3 playerPos = damasciumPosition();\n")
				.replace("\nin vec4 glColor;\n",
						"\nvec4 glColor = vec4(vec3(damasciumFace.x & 65535u, damasciumFace.x >> 16, damasciumFace.y & 65535u) / 65535.0, float(damasciumFace.y >> 16 & 255u) / 255.0);\n");
		if (light.length() == before || !onlyConstantInputs(light, vertex)) {
			return Optional.empty();
		}
		int firstUse = light.indexOf("\nint mat = ");
		if (firstUse < 0) {
			return Optional.empty();
		}
		firstUse = Math.min(firstUse, firstReplaced(light));
		light = light.substring(0, firstUse + 1) + READ_BACK + light.substring(firstUse + 1);
		light = light.replace(MAIN,
				"\nvoid main() {\nif (damasciumFace.z >> 31 == 0u || texelFetch(damascium_vanilla, ivec2(gl_FragCoord.xy), 0).r < 1.0) discard;\n");

		String jitter = vertex.contains(JITTER) ? "TAAJitter(vec2(0.0), 1.0)" : "vec2(0.0)";
		return Optional.of(new ShaderSplit(
				extend(vertex, RECORD_OUTPUTS, RECORD),
				GEOMETRY_FRAGMENT,
				fading,
				extend(vertex, "flat out vec2 damascium_jitter;\n", "damascium_jitter = " + jitter + ";\n"
						+ "gl_Position = vec4(vec2(gl_VertexID & 1, gl_VertexID >> 1) * 4.0 - 1.0, 0.0, 1.0);\n"),
				light,
				Float.parseFloat(fade.group(1)),
				Float.parseFloat(fade.group(2)),
				SCREEN_TEXTURE.matcher(fragment).results()
						.allMatch(sampler -> count(fragment, sampler.group(1)) == count(fragment, " " + sampler.group(1) + ";"))));
	}

	/** True if a LOD ends up exactly where DH placed it, so what faces away from the camera still does on screen. */
	public static boolean keepsPositions(String vertex) {
		int at = vertex.indexOf(POSITION);
		if (at < 0) {
			return false;
		}
		String rest = vertex.substring(at + POSITION.length());
		if (rest.startsWith(JITTER)) {
			rest = rest.substring(JITTER.length());
		}
		return !rest.contains("gl_Position");
	}

	private static int firstReplaced(String light) {
		int first = Integer.MAX_VALUE;
		for (var name : new String[] {"\nint mat = int(damascium", "\nvec2 lmCoord = vec2(damascium",
			"\nvec3 normal = normalize(iris_NormalMatrix * damascium",
			"\nvec3 playerPos = damascium", "\nvec4 glColor = vec4(damascium"}) {
			int at = light.indexOf(name);
			first = at < 0 ? first : Math.min(first, at);
		}
		return first;
	}

	/** Whatever is still an input must not depend on the vertex, because the light pass has no real vertices. */
	private static boolean onlyConstantInputs(String light, String vertex) {
		var inputs = INPUT.matcher(light);
		while (inputs.find()) {
			String input = inputs.group();
			if (input.equals("in float iris_FogFragCoord;")) {
				if (count(light, "iris_FogFragCoord") > 1) {
					return false;
				}
				continue;
			}
			for (var name : input.substring(input.indexOf("vec3 ") + 5, input.length() - 1).split(", ")) {
				if (!input.startsWith("flat in vec3 ") || !isConstant(vertex, name)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isConstant(String vertex, String name) {
		var assignment = Pattern.compile("(?m)^" + Pattern.quote(name) + " = (.*);$").matcher(vertex);
		if (!assignment.find()) {
			return false;
		}
		String value = assignment.group(1);
		return !Pattern
				.compile(
						"\\b(_vert_\\w+|position|getVertexPosition|vPosition|irisExtra|iris_color|gl_\\w+|playerPos|normal|modelOffset)\\b")
				.matcher(value).find()
				&& !assignment.find();
	}

	private static String extend(String vertex, String declaration, String statements) {
		int main = vertex.indexOf("\nvoid main() {\n") + 1;
		int end = vertex.lastIndexOf('}');
		return vertex.substring(0, main) + declaration + vertex.substring(main, end) + statements + vertex.substring(end);
	}

	private static int count(String text, String part) {
		int count = 0;
		for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
			count++;
		}
		return count;
	}
}
