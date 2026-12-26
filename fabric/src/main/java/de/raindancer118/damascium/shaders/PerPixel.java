package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns a program that draws faces of far terrain into one that colors pixels. It finds the number of the face in front in a texture and
 * works its corners out with the vertex shader of the pack, so there is nothing left to draw but the screen. See docs/proof/far.md, 5
 */
final class PerPixel {
	private static final String SCREEN = """
			#version 430 core
			void main() { gl_Position = vec4(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0, 0.0, 1.0); }
			""";
	/** Stands in front of all names of the vertex shader, the fragment shader may have the same ones. */
	private static final String OF_CORNER = "damascium_v";
	/** What the vertex shader gets from the draw otherwise, or does for it. */
	private static final Map<String, Item> CORNERS = byName("""
			uint damascium_listed() { return damascium_picked; }
			bool damascium_isNear(ivec3 corner, uint side) { return false; }
			void damascium_outputs() {}
			void damascium_findFace() {}
			const bool damascium_Probing = false;
			""");
	/** Finds what all corners have in common, instead of damascium_findFace() for each of them. */
	private static final String FACE = "damascium_readFace";
	/** Leaves only the block of the face that the pixel shows. Not every program has it. */
	private static final String BLOCK_OF_FACE = "damascium_takeBlock";
	private static final Map<String, Item> SLOPES = byName("""
			vec2 damascium_right(vec2 onFace) { return damascium_toRight; }
			vec2 damascium_up(vec2 onFace) { return damascium_toUp; }
			""");
	/** The value that {@link #SLOPES} are of. */
	private static final String SLOPING = "damascium_placeOnFace";
	/** The slopes of what comes right from the corners, by what a pack asks for them with. The triangle says them. */
	private static final Map<String, String> SLOPES_OF = Map.of("dFdx", "damascium_rightOf_", "dFdxFine", "damascium_rightOf_",
			"dFdxCoarse",
			"damascium_rightOf_", "dFdy", "damascium_aboveOf_", "dFdyFine", "damascium_aboveOf_", "dFdyCoarse", "damascium_aboveOf_",
			"fwidth",
			"damascium_widthOf_", "fwidthFine", "damascium_widthOf_", "fwidthCoarse", "damascium_widthOf_");
	/** They look at the pixels around, and those may belong to another face. */
	private static final Set<String> NEIGHBOURS = Set.of("dFdx", "dFdy", "fwidth", "dFdxFine", "dFdyFine", "fwidthFine", "dFdxCoarse",
			"dFdyCoarse", "fwidthCoarse", "interpolateAtCentroid", "interpolateAtSample", "interpolateAtOffset", "textureQueryLod");
	/** They do so as well, to choose between the sizes of a texture. */
	private static final Set<String> UNSIZED = Set.of("texture", "textureOffset", "textureProj", "textureProjOffset");
	private static final Set<String> CHANGES = Set.of("=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<=", ">>=", "++", "--");
	private static final Set<String> BLENDINGS = Set.of("noperspective", "sample");

	private static final String HEAD = """

			uniform usampler2D damascium_Marks;
			uniform sampler2D damascium_FarDepth;
			uint damascium_picked;
			vec4 damascium_pixel;
			vec2 damascium_toRight;
			vec2 damascium_toUp;""";
	/** Where the picture is so many pixels beside this one, and how much each corner counts there. */
	private static final String WEIGHTS = """

			vec2 damascium_seen(vec2 aside) { return (gl_FragCoord.xy + aside) * 2.0 / vec2(textureSize(damascium_Marks, 0)) - 1.0; }
			vec3 damascium_weights(DamasciumCorner first, DamasciumCorner second, DamasciumCorner third, vec2 aside) {
			vec2 place = damascium_seen(aside);
			vec2 a = first.position.xy - place * first.position.w;
			vec2 b = second.position.xy - place * second.position.w;
			vec2 c = third.position.xy - place * third.position.w;
			vec3 weights = vec3(b.x * c.y - b.y * c.x, c.x * a.y - c.y * a.x, a.x * b.y - a.y * b.x);
			return weights / (weights.x + weights.y + weights.z);
			}""";
	private static final String TRIANGLE = """
			damascium_first = damascium_corner(damascium_begin);
			damascium_second = damascium_corner(damascium_begin + 1);
			damascium_third = damascium_corner(damascium_begin + 2 & 3);
			damascium_here = max(damascium_weights(damascium_first, damascium_second, damascium_third, vec2(0.0)), OUTSIDE);
			damascium_here /= damascium_here.x + damascium_here.y + damascium_here.z;
			""";
	/**
	 * The pack may move the picture by less than a pixel, then this one may lie a bit outside of its block. But if the pack bends the whole
	 * world, the block is another one, and only the whole face is right.
	 */
	private static final String BLOCK = """
			damascium_begin = CUT(damascium_seen(vec2(0.0)));
			for (float damascium_outside = 0.25;; damascium_outside = 0.0) {
			TRIANGLE
			vec4 damascium_shown = damascium_here.x * damascium_first.position + damascium_here.y * damascium_second.position
			+ damascium_here.z * damascium_third.position;
			vec2 damascium_away = (damascium_shown.xy / damascium_shown.w - damascium_seen(vec2(0.0))) * vec2(textureSize(damascium_Marks, 0));
			if (damascium_outside == 0.0 || dot(damascium_away, damascium_away) < 16.0) break;
			FACE();
			damascium_begin = int(damascium_mark & 2u);
			}
			"""
			.replace("TRIANGLE\n", TRIANGLE.replace("OUTSIDE", "-damascium_outside")).replace("CUT", named(BLOCK_OF_FACE));

	private final Shader merged = new Shader();
	private final Source vertex;
	private final Source fragment;
	private final StringBuilder out = new StringBuilder(1 << 15);
	/** Uniforms belong to the whole program, so both stages mean the same by their name. */
	private final Map<String, Item> uniforms = new HashMap<>();
	/** What the vertex shader hands on. */
	private final Map<String, Item> outputs = new LinkedHashMap<>();
	/** What the fragment shader gets, and the pack asks for the {@link #SLOPES_OF}. */
	private final Set<String> sloping = new LinkedHashSet<>();
	/** All names that get {@link #OF_CORNER} in front. */
	private final Set<String> ofCorner = new HashSet<>(Set.of("gl_Position", "gl_VertexID"));

	private record Source(int version, Set<String> extensions, List<Item> items) {
		static Source of(String text, String place) {
			int version = 0;
			var extensions = new LinkedHashSet<String>();
			var code = new StringBuilder(text.length());
			for (var line : text.lines().toList()) {
				if (line.startsWith("#version")) {
					version = Integer.parseInt(line.split(" ")[1]);
				} else if (line.startsWith("#extension")) {
					extensions.add(line);
				} else if (!line.startsWith("#")) {
					code.append(line).append('\n');
				}
			}
			return new Source(version, extensions, Item.parse(Lexer.list(code.toString()), place));
		}
	}

	private PerPixel(Shader shader) {
		vertex = Source.of(shader.sources.get(Stage.VERTEX), "the vertex shader of far terrain");
		fragment = Source.of(shader.sources.get(Stage.FRAGMENT), "the fragment shader of far terrain");
	}

	/**
	 * @param kind of the faces that it colors, 0 or 1
	 * @throws PackException if the pack does something that needs the faces themselves
	 */
	static Shader of(Shader shader, int kind) {
		return new PerPixel(shader).merge(kind);
	}

	/** Lets a program write down which face is in front, with a number that says the same as {@link #main}. */
	static void mark(Map<Stage, String> sources, int kind) {
		sources.computeIfPresent(Stage.VERTEX, (stage, source) -> withMain(source, "flat out uint damascium_marked;",
				"damascium_marked = damascium_quad << 2 | (uint(gl_VertexID & 3) == 0u ? 2u : 0u) | " + kind + "u;"));
		sources.computeIfPresent(Stage.FRAGMENT,
				(stage, source) -> withMain(source, "flat in uint damascium_marked;\nlayout(location = 0) out uint damascium_mark;",
						"damascium_mark = damascium_marked;"));
	}

	/** Adds something in front of the last function, which is main(), and at its end. */
	private static String withMain(String source, String declaration, String code) {
		int main = source.lastIndexOf("\nvoid main() {");
		int end = source.lastIndexOf('}');
		return source.substring(0, main) + "\n" + declaration + source.substring(main, end) + " " + code + " }\n";
	}

	private static Map<String, Item> byName(String code) {
		var items = new HashMap<String, Item>();
		Item.parse(Lexer.list(code), "PerPixel").forEach(item -> items.put(item.name(), item));
		return items;
	}

	private Shader merge(int kind) {
		out.append("#version ").append(Math.max(vertex.version, fragment.version)).append(" core\n");
		var extensions = new LinkedHashSet<>(vertex.extensions);
		extensions.addAll(fragment.extensions);
		extensions.forEach(extension -> out.append(extension).append('\n'));
		out.append(HEAD);
		var resets = writeCorners(corners());
		var inputs = fragment.items.stream().filter(item -> item.kind() == Item.Kind.VARIABLE && item.storage().equals("in"))
				.map(this::input).toList();
		writeCorner(inputs, resets);
		var late = writePixels(inputs);
		writeMain(inputs, late, kind);
		merged.sources.put(Stage.VERTEX, SCREEN);
		merged.sources.put(Stage.FRAGMENT, out.toString());
		return merged;
	}

	// The vertex shader

	/** @return what it needs once nobody has to draw the face */
	private List<Item> corners() {
		var declarations = new Declarations();
		for (var item : vertex.items) {
			if (item.kind() == Item.Kind.OTHER && item.has("invariant")) {
				continue;
			}
			var replaced = CORNERS.getOrDefault(item.name(), item);
			boolean isAttribute = item.kind() == Item.Kind.VARIABLE && item.storage().equals("in");
			boolean isBlock = item.kind() == Item.Kind.BLOCK && !item.storage().equals("buffer");
			refuse(item.kind() == Item.Kind.OTHER || item.isBuiltIn() || isAttribute || isBlock, item);
			declarations.add(replaced);
		}
		if (!declarations.isKnown(FACE) || !declarations.isKnown("damascium_listed")) {
			throw new PackException("its corners come from somewhere else");
		}
		declarations.need("main");
		declarations.need(FACE);
		declarations.need(BLOCK_OF_FACE);
		for (var index = declarations.nextUnread(); index != null; index = declarations.nextUnread()) {
			var item = declarations.get(index);
			for (var part : List.of(item.type(), item.rest())) {
				part.stream().filter(Token::isName).forEach(token -> declarations.need(token.text()));
			}
		}
		return declarations.needed();
	}

	/** @return code that gives all variables their first value again that change */
	private String writeCorners(List<Item> items) {
		for (var item : items) {
			check(item, ofCorner);
			if (item.storage().equals("uniform")) {
				uniforms.put(item.name(), item);
			} else if (item.kind() == Item.Kind.BLOCK && item.name() == null) {
				ofCorner.add(item.typeName());
				ofCorner.addAll(item.members());
			} else {
				ofCorner.add(item.name());
			}
			if (item.isOutput()) {
				outputs.put(item.name(), item);
			}
		}
		var changed = changed(items);
		var resets = new StringBuilder();
		for (var item : items) {
			renamed(item).print(out);
			boolean mayChange = item.kind() == Item.Kind.VARIABLE && !item.rest().isEmpty() && !item.storage().equals("uniform")
					&& !item.has("const");
			if (mayChange && changed.contains(item.name())) {
				resets.append(assignment(renamed(item)));
			}
		}
		return resets.toString();
	}

	private Item renamed(Item item) {
		if (item.storage().equals("uniform")) {
			return item;
		}
		boolean isStruct = item.kind() == Item.Kind.STRUCT || item.kind() == Item.Kind.BLOCK && item.name() != null;
		var qualifiers = item.isOutput() ? List.<Token>of() : item.qualifiers();
		String name = item.name() == null ? null : named(item.name());
		return new Item(item.kind(), qualifiers, renamed(item.type(), isStruct), name, renamed(item.rest(), isStruct));
	}

	private List<Token> renamed(List<Token> tokens, boolean isStruct) {
		var renamed = new ArrayList<Token>(tokens.size());
		for (int i = 0; i < tokens.size(); i++) {
			var token = tokens.get(i);
			boolean isOwn = isGlobal(tokens, i) && ofCorner.contains(token.text()) && !(isStruct && Item.isMember(tokens, i));
			renamed.add(isOwn ? token.named(named(token.text())) : token);
		}
		return renamed;
	}

	private static String named(String name) {
		return OF_CORNER + (name.startsWith("gl_") ? name.substring(3) : name);
	}

	/** Whether it is a name that does not only count for what stands in front of it. */
	private static boolean isGlobal(List<Token> tokens, int at) {
		return tokens.get(at).isName() && (at == 0 || !tokens.get(at - 1).is("."));
	}

	/** Which variables get a new value somewhere, or are handed to a function that could give them one. */
	private static Set<String> changed(List<Item> items) {
		var changing = new HashSet<String>();
		for (var item : items) {
			if (item.isFunction() && item.rest().stream().anyMatch(token -> token.is("out") || token.is("inout"))) {
				changing.add(item.name());
			}
		}
		var changed = new HashSet<String>();
		for (var item : items) {
			var code = item.rest();
			for (int i = 0; item.kind() == Item.Kind.FUNCTION && i < code.size(); i++) {
				if (!code.get(i).isName()) {
					continue;
				}
				if (changing.contains(code.get(i).text())) {
					code.subList(i, Math.min(Item.close(code, i) + 1, code.size())).stream().filter(Token::isName)
							.forEach(token -> changed.add(token.text()));
				}
				boolean isStep = i > 0 && (code.get(i - 1).is("++") || code.get(i - 1).is("--"));
				if (isStep || CHANGES.contains(code.get(behind(code, i)).text())) {
					changed.add(code.get(i).text());
				}
			}
		}
		return changed;
	}

	/** Where the code goes on behind something like "places[2].xy". */
	private static int behind(List<Token> code, int at) {
		int next = at + 1;
		while (next + 1 < code.size() && (code.get(next).is("[") || code.get(next).is("."))) {
			next = code.get(next).is("[") ? Item.close(code, next) + 1 : next + 2;
		}
		return Math.min(next, code.size() - 1);
	}

	/** @return " name = value;" for a variable that is declared with one */
	private static String assignment(Item item) {
		var rest = item.rest();
		int value = 0;
		while (value < rest.size() && !rest.get(value).is("=")) {
			value++;
		}
		for (var part : List.of(item.type(), rest.subList(0, value))) {
			for (int i = 0; i + 1 < part.size(); i++) {
				if (part.get(i).is("[") && part.get(i + 1).is("]")) {
					throw new PackException(item.name() + " gets its size from its value");
				}
			}
		}
		return "\n" + item.name() + Token.print(rest.subList(value, rest.size())) + ";";
	}

	/** One run of the vertex shader. */
	private void writeCorner(List<Item> inputs, String resets) {
		out.append("\nstruct DamasciumCorner { vec4 position;");
		inputs.forEach(input -> out.append(' ').append(input.typeName()).append(' ').append(input.name()).append(';'));
		out.append(" };\nDamasciumCorner damascium_corner(int damascium_number) {").append(resets);
		out.append('\n').append(named("gl_VertexID")).append(" = damascium_number;\n").append(named("main"))
				.append("();\nreturn DamasciumCorner(")
				.append(named("gl_Position"));
		inputs.forEach(input -> out.append(", ").append(named(input.name())));
		out.append(");\n}").append(WEIGHTS);
		out.insert(out.indexOf(HEAD) + HEAD.length(), "\nint " + named("gl_VertexID") + ";\nvec4 " + named("gl_Position") + ";");
	}

	// The fragment shader

	/** @return the same variable without what connects it to the vertex shader, "flat" stays */
	private Item input(Item item) {
		var output = outputs.get(item.name());
		if (output == null || !output.typeName().equals(item.typeName())) {
			throw new PackException("nobody writes " + item.name());
		}
		boolean isFlat = output.has("flat") || item.has("flat");
		boolean isNumber = item.typeName().matches("float|vec[234]|mat[234](x[234])?");
		boolean isWhole = item.typeName().matches("u?int|bool|[uib]vec[234]");
		boolean isBlended = BLENDINGS.stream().noneMatch(blending -> output.has(blending) || item.has(blending));
		refuse(!item.array().isEmpty() || !isBlended || !(isNumber || isWhole && isFlat), item);
		return Item.variable(isFlat ? "flat" : "", item.typeName(), item.name(), "");
	}

	/** @return code that sets the variables that GLSL would have set before main() */
	private String writePixels(List<Item> inputs) {
		var numbers = inputs.stream().filter(input -> input.typeName().matches("float|vec[234]") && !input.has("flat")).map(Item::name)
				.collect(Collectors.toSet());
		var items = fragment.items.stream().map(item -> withoutSlopes(SLOPES.getOrDefault(item.name(), item), numbers)).toList();
		var ofPixel = new HashSet<>(Set.of("gl_FragCoord"));
		inputs.forEach(input -> ofPixel.add(input.name()));
		for (var input : inputs) {
			for (var slope : sloping.contains(input.name()) ? Set.copyOf(SLOPES_OF.values()) : Set.<String>of()) {
				ofPixel.add(slope + input.name());
				out.append('\n').append(input.typeName()).append(' ').append(slope).append(input.name()).append(';');
			}
		}
		spread(ofPixel, items);
		var late = new StringBuilder();
		for (var item : items) {
			check(item, Set.of("gl_FragCoord"));
			boolean isInput = item.kind() == Item.Kind.VARIABLE && item.storage().equals("in");
			refuse(item.kind() == Item.Kind.OTHER || item.isBuiltIn(), item);
			refuse(item.kind() == Item.Kind.BLOCK && (item.storage().equals("in") || item.storage().equals("out")), item);
			var known = item.name() == null ? null : uniforms.get(item.name());
			if (known != null) {
				refuse(!item.storage().equals("uniform") || !known.type().equals(item.type()), item);
			} else if (isInput) {
				Item.variable("", item.typeName(), item.name(), "").print(out);
			} else if (item.kind() == Item.Kind.VARIABLE && item.storage().isEmpty() && !item.rest().isEmpty()
					&& ofPixel.contains(item.name())) {
				var ours = ofPixel(item);
				late.append(assignment(ours));
				new Item(ours.kind(), ours.qualifiers(), ours.type(), ours.name(), sizes(ours.rest())).print(out);
			} else {
				ofPixel(item).print(out);
			}
		}
		return late.toString();
	}

	/** @param known names of what the triangle knows the slope of */
	private Item withoutSlopes(Item item, Set<String> known) {
		if (item.kind() != Item.Kind.FUNCTION && item.kind() != Item.Kind.VARIABLE) {
			return item;
		}
		var code = new ArrayList<>(item.rest());
		for (int i = 0; i + 3 < code.size(); i++) {
			String slope = SLOPES_OF.get(code.get(i).text());
			if (slope == null || !code.get(i + 1).is("(")) {
				continue;
			}
			var of = code.get(i + 2);
			int end = Item.close(code, i + 1);
			boolean isWhole = end == i + 3 || end == i + 5 && code.get(i + 3).is(".");
			if (isWhole && known.contains(of.text()) && !declares(item.rest(), of.text())) {
				sloping.add(of.text());
				code.set(i + 2, of.named(slope + of.text()));
				code.remove(i);
			}
		}
		return new Item(item.kind(), item.qualifiers(), item.type(), item.name(), code);
	}

	/** Whether a function has a variable of its own with this name. Rather once too often. */
	private static boolean declares(List<Token> code, String name) {
		int depth = 0;
		for (int i = 0; i < code.size(); i++) {
			var token = code.get(i);
			depth += token.is("(") ? 1 : token.is(")") ? -1 : 0;
			if (token.is(name) && i > 0) {
				var before = code.get(i - 1);
				if (before.isName() && !before.is("return") || before.is("]") || before.is(",") && depth == 0) {
					return true;
				}
			}
		}
		return false;
	}

	private static List<Token> sizes(List<Token> rest) {
		int value = 0;
		while (!rest.get(value).is("=")) {
			value++;
		}
		return rest.subList(0, value);
	}

	/** Adds everything that uses one of the names, directly or not. */
	private static void spread(Set<String> names, List<Item> items) {
		int before;
		do {
			before = names.size();
			for (var item : items) {
				boolean canUse = item.kind() == Item.Kind.FUNCTION || item.kind() == Item.Kind.VARIABLE;
				if (canUse && item.rest().stream().anyMatch(token -> token.isName() && names.contains(token.text()))) {
					names.add(item.name());
				}
			}
		} while (names.size() > before);
	}

	private Item ofPixel(Item item) {
		var rest = new ArrayList<Token>(item.rest().size());
		for (var token : item.rest()) {
			if (token.is("gl_FragCoord")) {
				rest.add(token.named("damascium_pixel"));
			} else if (!token.is("discard")) {
				// What it throws away is not marked
				rest.add(token);
			}
		}
		boolean isMain = item.kind() == Item.Kind.FUNCTION && item.name().equals("main");
		return new Item(item.kind(), item.qualifiers(), item.type(), isMain ? "damascium_shade" : item.name(), rest);
	}

	/** The names of the pack stay visible in here, so all others need a prefix. */
	private void writeMain(List<Item> inputs, String late, int kind) {
		out.append(
				"""

								void main() {
								uint damascium_mark = texelFetch(damascium_Marks, ivec2(gl_FragCoord.xy), 0).r;
								if (damascium_mark == 0xFFFFFFFFu || (damascium_mark & 1u) != KINDu) discard;
								damascium_picked = damascium_mark >> 2;
						FACE();
								int damascium_begin = int(damascium_mark & 2u);
								DamasciumCorner damascium_first, damascium_second, damascium_third;
								vec3 damascium_here;
								TRIANGLE
								damascium_pixel = vec4(gl_FragCoord.xy, texelFetch(damascium_FarDepth, ivec2(gl_FragCoord.xy), 0).r, 1.0 / dot(damascium_here,
								vec3(damascium_first.position.w, damascium_second.position.w, damascium_third.position.w)));
								"""
						.replace("KIND", String.valueOf(kind))
						.replace("TRIANGLE\n", ofCorner.contains(BLOCK_OF_FACE) ? BLOCK : TRIANGLE.replace("OUTSIDE", "0.0"))
						.replace("FACE", named(FACE)));
		for (var input : inputs) {
			String name = input.name();
			String value = input.has("flat") ? "damascium_third." + name : blended(name, "damascium_here");
			out.append(name).append(" = ").append(value).append(";\n");
		}
		writeSlopes(inputs);
		out.append(late.stripLeading()).append("\ndamascium_shade();\n}\n");
	}

	private void writeSlopes(List<Item> inputs) {
		var ofFace = inputs.stream().filter(input -> input.name().endsWith(SLOPING) && !input.has("flat")).map(Item::name).findAny();
		if (ofFace.isEmpty() && sloping.isEmpty()) {
			return;
		}
		out.append("""
				vec2 damascium_way = 1.0 - 2.0 * mod(floor(gl_FragCoord.xy), 2.0);
				vec3 damascium_aside = damascium_weights(damascium_first, damascium_second, damascium_third, vec2(damascium_way.x, 0.0));
				vec3 damascium_above = damascium_weights(damascium_first, damascium_second, damascium_third, vec2(0.0, damascium_way.y));
				""");
		ofFace.ifPresent(name -> writeSlope(name, "damascium_toRight", "damascium_toUp"));
		for (var name : sloping) {
			writeSlope(name, "damascium_rightOf_" + name, "damascium_aboveOf_" + name);
			out.append("damascium_widthOf_NAME = abs(damascium_rightOf_NAME) + abs(damascium_aboveOf_NAME);\n".replace("NAME", name));
		}
	}

	private void writeSlope(String name, String right, String up) {
		out.append(right).append(" = damascium_way.x * (").append(blended(name, "damascium_aside")).append(" - ").append(name)
				.append(");\n");
		out.append(up).append(" = damascium_way.y * (").append(blended(name, "damascium_above")).append(" - ").append(name).append(");\n");
	}

	private static String blended(String name, String weights) {
		return "damascium_first.NAME + WEIGHTS.y * (damascium_second.NAME - damascium_first.NAME) + WEIGHTS.z * (damascium_third.NAME - damascium_first.NAME)"
				.replace("NAME", name).replace("WEIGHTS", weights);
	}

	// What does not work

	private static void refuse(boolean isStrange, Item item) {
		if (isStrange) {
			throw new PackException("it has " + Token.print(item.qualifiers()) + " " + Token.print(item.type()).trim() + " " + item.name());
		}
	}

	/** @param known names of GLSL that have a meaning here */
	private void check(Item item, Set<String> known) {
		var code = item.rest();
		for (int i = 0; i < code.size(); i++) {
			String name = code.get(i).text();
			if (!isGlobal(code, i)) {
				continue;
			}
			if (NEIGHBOURS.contains(name) || name.startsWith("gl_") && !name.startsWith("gl_Max") && !known.contains(name)) {
				throw new PackException("it asks for " + name);
			}
			if (UNSIZED.contains(name) && i + 3 < code.size() && code.get(i + 1).is("(")) {
				var texture = code.get(i + 2);
				if (!code.get(i + 3).is(",") || !isSampler(texture.text())) {
					throw new PackException("it calls " + name + " with something unknown");
				}
				merged.unsized.add(texture.text());
			}
		}
	}

	private boolean isSampler(String name) {
		for (var source : List.of(vertex, fragment)) {
			for (var item : source.items) {
				if (name.equals(item.name()) && item.kind() == Item.Kind.VARIABLE && item.storage().equals("uniform")) {
					return true;
				}
			}
		}
		return false;
	}
}
