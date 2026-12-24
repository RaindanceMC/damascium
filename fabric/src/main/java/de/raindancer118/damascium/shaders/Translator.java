// The rules follow Iris (pipeline.transform, LGPL-3.0, https://github.com/IrisShaders/Iris), but work on tokens instead of a syntax tree.
package de.raindancer118.damascium.shaders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns one stage of a program into core profile GLSL. It starts at main() and only writes down what can be reached from there.
 * The last stage comes first, so that the ones before know what it reads.
 */
final class Translator {
	/** A value that a stage reads from the one before. For stages that see several vertices the array over them is left out. */
	record Link(String name, String type, String array, List<Token> interpolation) {}

	private static final int DEEPEST = 100;
	private static final int MOST_OUTPUTS = 16;
	private static final Set<String> INTERPOLATIONS = Set.of("flat", "smooth", "noperspective", "centroid", "sample", "patch");
	/** Their functions are part of the language by now, and strict drivers do not know the old names. */
	private static final Set<String> OLD_EXTENSIONS = Set.of("GL_EXT_gpu_shader4", "GL_ARB_shader_texture_lod",
			"GL_EXT_shader_texture_lod");
	private static final String FOG = "uniform float iris_FogDensity; uniform float iris_FogStart; uniform float iris_FogEnd; uniform vec4 iris_FogColor;";
	private static final String COLORS = "%1$s vec4 iris_FrontColor; %1$s vec4 iris_FrontSecondaryColor; %1$s float iris_FogFragCoord; %1$s vec4 iris_TexCoord[%2$d];";
	private static final String BACK_COLORS = "vec4 iris_BackColor; vec4 iris_BackSecondaryColor; vec4 iris_ClipVertex;";
	private static final String[] FOG_VALUES = {"color", "iris_FogColor", "density", "iris_FogDensity", "start", "iris_FogStart", "end",
		"iris_FogEnd", "scale", "(1.0 / (iris_FogEnd - iris_FogStart))"};
	/** Color and depth textures, whose content is another one after the depth was drawn */
	private static final Pattern DRAWN_TO = Pattern.compile("(color|depth)tex\\d+|gcolor|gdepth(tex)?|gnormal|composite|gaux[1-4]");
	private static final Token OPEN = new Token(Token.SYMBOL, "(", Token.NONE);
	private static final Token CLOSE = new Token(Token.SYMBOL, ")", Token.NONE);
	private static final List<Token> FTRANSFORM = tokens("gl_ModelViewProjectionMatrix * gl_Vertex");
	private static final List<Token> WATER_WAVE = tokens("(worldpos.y + 0.01)");
	private static final Map<String, Inputs.Value> VERTEX_VALUES = new HashMap<>();
	private static final Map<String, Inputs.Value> VALUES = new HashMap<>();
	/** The types that packs expect behind the names of the game, declared or not */
	private static final Map<String, String> TYPES = new HashMap<>(
			Map.of("vaPosition", "vec3", "vaColor", "vec4", "vaNormal", "vec3", "vaUV0", "vec2", "vaUV1", "vec2", "vaUV2", "vec2"));

	/** Noble asks newer versions of Distant Horizons for textures */
	private static final Map<String, List<Token>> FUNCTIONS = Map.of("dh_hasTexture", tokens("bool dh_hasTexture() { return false; }"),
			"dh_sampleTexture", tokens("vec4 dh_sampleTexture() { return vec4(0); }"));

	static {
		old(VERTEX_VALUES, "gl_Vertex", "vec4", "vec4(0, 0, 0, 1)");
		old(VERTEX_VALUES, "gl_Normal", "vec3", "vec3(0, 0, 1)");
		old(VERTEX_VALUES, "gl_Color", "vec4", "vec4(1)");
		old(VERTEX_VALUES, "gl_SecondaryColor", "vec4", "vec4(0, 0, 0, 1)");
		old(VERTEX_VALUES, "gl_FogCoord", "float", "0.0");
		for (int i = 0; i < 8; i++) {
			// Since Minecraft 1.15 the third is the second, before that the fourth was the middle of the sprite
			old(VERTEX_VALUES, "gl_MultiTexCoord" + i, "vec4", i == 2 ? "gl_MultiTexCoord1" : "vec4(0, 0, 0, 1)");
			old(VALUES, "gl_TextureMatrix[" + i + "]", "mat4", "mat4(1)");
		}
		// Programs for Distant Horizons, 0 is a block that nobody knows
		old(VERTEX_VALUES, "dhMaterialId", "int", "0");
		VERTEX_VALUES.put("vaPosition", new Inputs.Value("vec4", "gl_Vertex"));
		VERTEX_VALUES.put("vaColor", new Inputs.Value("vec4", "gl_Color"));
		VERTEX_VALUES.put("vaNormal", new Inputs.Value("vec3", "gl_Normal"));
		VERTEX_VALUES.put("vaUV0", new Inputs.Value("vec4", "gl_MultiTexCoord0"));
		VERTEX_VALUES.put("vaUV1", new Inputs.Value("ivec2", "ivec2(0, 10)"));
		VERTEX_VALUES.put("vaUV2", new Inputs.Value("vec4", "gl_MultiTexCoord1"));
		for (var matrix : List.of("ModelView", "Projection", "ModelViewProjection")) {
			String name = "gl_" + matrix + "Matrix";
			old(VALUES, name, "mat4", matrix.equals("ModelViewProjection") ? "gl_ProjectionMatrix * gl_ModelViewMatrix" : "mat4(1)");
			old(VALUES, name + "Inverse", "mat4", "inverse(" + name + ")");
			old(VALUES, name + "Transpose", "mat4", "transpose(" + name + ")");
			old(VALUES, name + "InverseTranspose", "mat4", "transpose(" + name + "Inverse)");
		}
		old(VALUES, "gl_NormalMatrix", "mat3", "mat3(transpose(inverse(gl_ModelViewMatrix)))");
		VALUES.put("modelViewMatrix", new Inputs.Value("mat4", "gl_ModelViewMatrix"));
		VALUES.put("modelViewMatrixInverse", new Inputs.Value("mat4", "gl_ModelViewMatrixInverse"));
		VALUES.put("projectionMatrix", new Inputs.Value("mat4", "gl_ProjectionMatrix"));
		VALUES.put("projectionMatrixInverse", new Inputs.Value("mat4", "gl_ProjectionMatrixInverse"));
		VALUES.put("normalMatrix", new Inputs.Value("mat3", "gl_NormalMatrix"));
		VALUES.put("textureMatrix", new Inputs.Value("mat4", "gl_TextureMatrix[0]"));
		VALUES.put("chunkOffset", new Inputs.Value("vec3", "vec3(0)"));
	}

	private final Stage stage;
	private final String place;
	private final Inputs inputs;
	private final AlphaTest alphaTest;
	private final Warnings warnings;
	private final int version;
	private final List<Item> items = new ArrayList<>();
	/** The items as they are written down, null for what nobody needs */
	private final List<Item> written = new ArrayList<>();
	private final Map<String, List<Integer>> declared = new HashMap<>();
	private final Deque<Integer> open = new ArrayDeque<>();
	private final Set<String> functions = new HashSet<>();
	private final Set<String> constants = new HashSet<>();
	private final Set<String> localConstants = new HashSet<>();
	private final Map<String, String> renames = new HashMap<>();
	private final Map<String, List<Token>> values = new HashMap<>();
	private final Map<String, Integer> outputs = new HashMap<>();
	/** Outputs that need another type than the pack gives them, with the value they get at the end */
	private final Map<String, String> casts = new LinkedHashMap<>();
	/** Statements before and behind the main() of the pack */
	private final List<Token> before = new ArrayList<>();
	private final List<Token> behind = new ArrayList<>();
	/** Attributes that became variables, which have to be read again each time that main() runs */
	private final List<Integer> attributes = new ArrayList<>();
	private final boolean fragmentArray;
	private final boolean invariant;
	/** Where the declarations of the pack begin and end. What is added later belongs in front of them. */
	private final int first;
	private final int last;

	/** @param texCoords how many of gl_TexCoord the program uses in any stage */
	private Translator(Stage stage, String place, Preprocessor.Result source, Inputs inputs, AlphaTest alphaTest, int texCoords,
			Warnings warnings, Map<String, Link> wanted, boolean invariant) {
		this.stage = stage;
		this.place = place;
		this.inputs = inputs;
		this.alphaTest = alphaTest;
		this.warnings = warnings;
		version = version(source.version());
		this.invariant = invariant;
		fragmentArray = count(source.tokens(), "gl_FragData") > MOST_OUTPUTS;
		var pack = Item.parse(source.tokens(), place);
		for (var item : pack) {
			if (item.name() != null && item.name().startsWith("iris_")) {
				throw new PackException(item.name() + " in " + place + " is a name that only the loader may use");
			}
			if (item.kind() == Item.Kind.FUNCTION || item.kind() == Item.Kind.PROTOTYPE) {
				functions.add(item.name());
			} else if (item.kind() == Item.Kind.VARIABLE && item.typeName().contains("sampler")
					&& (item.name().equals("texture") || item.name().equals("gcolor"))) {
				renames.put(item.name(), "gtexture");
			}
		}
		for (var item : Item.parse(List.of(Lexer.tokens(prelude(texCoords))), place)) {
			add(item, false, wanted);
		}
		for (var item : inputs.declarations) {
			add(item, false, wanted);
		}
		first = items.size();
		var locations = locations(pack);
		for (var item : pack) {
			add(stage == Stage.FRAGMENT ? withLocation(item, locations) : item, true, wanted);
		}
		last = items.size();
	}

	private static void old(Map<String, Inputs.Value> values, String name, String type, String expression) {
		values.put(name, new Inputs.Value(type, expression));
		TYPES.put(name, type);
	}

	/** Translates all stages of a program or a single compute shader. */
	static Shader translate(String name, Preprocessor.Result[] sources, Inputs inputs, AlphaTest alphaTest, Warnings warnings) {
		int texCoords = 1;
		for (var source : sources) {
			texCoords = source == null ? texCoords : Math.max(texCoords, Math.min(8, count(source.tokens(), "gl_TexCoord")));
		}
		var shader = new Shader();
		Map<String, Link> wanted = Map.of();
		for (int i = sources.length - 1; i >= 0; i--) {
			if (sources[i] != null) {
				var stage = Stage.values()[i];
				var translator = new Translator(stage, name + stage.ending, sources[i], inputs, alphaTest, texCoords, warnings, wanted,
						shader.depthFragment != null);
				shader.sources.put(stage, translator.write(wanted, sources[i].extensions(), shader));
				wanted = translator.links();
			}
		}
		return shader;
	}

	/** The highest number in brackets behind the name plus one, very much if there is something else in them. */
	private static int count(List<Token> tokens, String name) {
		int count = 0;
		for (int i = 0; i < tokens.size(); i++) {
			if (tokens.get(i).is(name)) {
				count = Math.max(count, hasNumber(tokens, i, tokens.size()) ? number(tokens.get(i + 2).text()) + 1 : Integer.MAX_VALUE);
			}
		}
		return count;
	}

	private static boolean hasNumber(List<Token> tokens, int name, int to) {
		return name + 3 < to && tokens.get(name + 1).is("[") && tokens.get(name + 2).kind() == Token.NUMBER && tokens.get(name + 3).is("]");
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text.endsWith("u") ? text.substring(0, text.length() - 1) : text);
		} catch (NumberFormatException broken) {
			return MOST_OUTPUTS;
		}
	}

	private int version(String text) {
		int lowest = switch (stage) {
			// gl_PerVertex has other members in 450, so these stages have to agree
			case VERTEX, GEOMETRY -> Math.max(330, inputs.version);
			case CONTROL, EVALUATION -> Math.max(400, inputs.version);
			case COMPUTE -> 430;
			default -> 330;
		};
		try {
			return text == null ? lowest : Math.max(lowest, Integer.parseInt(text.split(" ")[0]));
		} catch (NumberFormatException broken) {
			throw new PackException("Cannot read #version " + text + " in " + place);
		}
	}

	private String prelude(int texCoords) {
		var text = new StringBuilder(FOG);
		if (stage == Stage.FRAGMENT) {
			text.append(COLORS.formatted("in", texCoords));
			if (fragmentArray) {
				text.append("layout(location = 0) out vec4 iris_FragData[8];");
			}
			for (int i = 0; i < MOST_OUTPUTS && !fragmentArray; i++) {
				text.append("layout(location = ").append(i).append(") out vec4 iris_FragData").append(i).append(';');
			}
		} else if (stage != Stage.COMPUTE && stage != Stage.CONTROL) {
			text.append(COLORS.formatted("out", texCoords)).append(BACK_COLORS);
		}
		if (stage == Stage.GEOMETRY) {
			text.append("void iris_EmitVertex();");
		}
		return text.toString();
	}

	// Declarations

	private static List<Token> tokens(String text) {
		return List.of(Lexer.tokens(text));
	}

	private static List<Token> spaced(String text) {
		var tokens = Lexer.tokens(text);
		tokens[0] = tokens[0].behind(Token.SPACE);
		return List.of(tokens);
	}

	private static Item variable(String qualifiers, String type, String name, String rest) {
		return new Item(Item.Kind.VARIABLE, tokens(qualifiers), tokens(type), name, rest.startsWith("=") ? spaced(rest) : tokens(rest));
	}

	private int put(Item item) {
		String name = item.name();
		int index = items.size();
		items.add(item);
		written.add(null);
		if (name != null) {
			declared.computeIfAbsent(name, any -> new ArrayList<>(1)).add(index);
		}
		if (item.kind() == Item.Kind.BLOCK) {
			declared.computeIfAbsent(item.typeName(), any -> new ArrayList<>(1)).add(index);
			if (name == null) {
				members(item.type(), index);
			}
		}
		if (item.kind() == Item.Kind.VARIABLE && item.storage().equals("const")) {
			constants.add(name);
		}
		return index;
	}

	/** Without a name for the block, what is in it can be used like any other variable. */
	private void members(List<Token> block, int index) {
		for (int i = 2; i + 1 < block.size(); i++) {
			var next = block.get(i + 1);
			if (block.get(i).isName() && (next.is(";") || next.is(",") || next.is("["))) {
				declared.computeIfAbsent(block.get(i).text(), any -> new ArrayList<>(1)).add(index);
			}
		}
	}

	private boolean isVariable(String name) {
		var known = declared.get(name);
		return known != null && items.get(known.getFirst()).kind() == Item.Kind.VARIABLE;
	}

	private void add(Item item, boolean fromPack, Map<String, Link> wanted) {
		if (item.kind() != Item.Kind.VARIABLE) {
			boolean function = item.kind() == Item.Kind.FUNCTION || item.kind() == Item.Kind.PROTOTYPE;
			put(function ? named(item, renamed(item.name(), true)) : item);
			return;
		}
		String name = renamed(item.name(), false);
		item = named(item, name);
		String storage = item.storage();
		if (isBuiltIn(item) || storage.isEmpty() || storage.equals("const") || storage.equals("shared") || storage.equals("buffer")) {
			put(item);
		} else if (isVariable(name)) {
			// Packs declare the same uniform in several files, only some drivers accept that
			return;
		} else if (storage.equals("uniform")) {
			if (!fromPack || !replaceUniform(item)) {
				put(item);
			}
		} else if (stage == Stage.VERTEX && !storage.equals("out") && !storage.equals("varying")) {
			if (fromPack && !inputs.kept.contains(name)) {
				replaceAttribute(item);
			} else {
				put(qualified(item, without(item.qualifiers(), Set.of("attribute", "in")), "in"));
			}
		} else if (stage == Stage.FRAGMENT ? storage.equals("out") : storage.equals("out") || storage.equals("varying")) {
			addOutput(item, wanted.get(name));
		} else {
			boolean flat = stage == Stage.FRAGMENT && Type.isFlat(item.typeName()) && !item.has("flat");
			put(qualified(item, without(item.qualifiers(), Set.of("varying", "in", "invariant", flat ? "smooth" : "")),
					flat ? "flat in" : "in"));
		}
	}

	/** Like "layout(depth_any) out float gl_FragDepth;" */
	private static boolean isBuiltIn(Item item) {
		return item.name() != null && item.name().startsWith("gl_");
	}

	private static boolean isOutput(Item item) {
		return item.kind() == Item.Kind.VARIABLE && item.storage().equals("out") && !isBuiltIn(item);
	}

	private static Item named(Item item, String name) {
		return name.equals(item.name()) ? item : new Item(item.kind(), item.qualifiers(), item.type(), name, item.rest());
	}

	private static Item qualified(Item item, List<Token> qualifiers, String more) {
		var all = new ArrayList<>(qualifiers);
		all.addAll(all.isEmpty() ? tokens(more) : spaced(more));
		return new Item(item.kind(), all, item.type(), item.name(), item.rest());
	}

	private static List<Token> without(List<Token> tokens, Set<String> names) {
		return tokens.stream().filter(token -> !names.contains(token.text())).toList();
	}

	/** @return false if it stays a uniform */
	private boolean replaceUniform(Item item) {
		var value = item.array().isEmpty() ? uniform(item.name()) : null;
		if (value != null) {
			put(calculated(item, value));
		}
		return value != null;
	}

	private void replaceAttribute(Item item) {
		var value = attribute(item.name());
		if (value == null) {
			// MakeUp declares blockEntityId like this
			value = uniform(item.name());
		}
		if (value == null) {
			warnings.add("Nobody gives the attribute " + item.name() + " to " + place);
			value = new Inputs.Value(item.typeName(), Type.nothing(item.typeName()));
		}
		attributes.add(put(calculated(item, value)));
	}

	/** Packs may use the names of the game without a declaration. If it is just a local variable, one more in front does not matter. */
	private void declare(String name) {
		if (FUNCTIONS.containsKey(name)) {
			reach(put(Item.parse(FUNCTIONS.get(name), place).getFirst()));
			return;
		}
		var value = stage == Stage.VERTEX ? attribute(name) : null;
		boolean attribute = value != null;
		if (value == null) {
			value = uniform(name);
		}
		if (value == null) {
			return;
		}
		int index = put(calculated(variable("", TYPES.getOrDefault(name, value.type()), name, ""), value));
		if (attribute) {
			attributes.add(index);
		}
		reach(index);
	}

	private Inputs.Value attribute(String name) {
		return inputs.vertex.getOrDefault(name, VERTEX_VALUES.get(name));
	}

	/** What the caller calculates instead of a uniform, or null */
	private Inputs.Value uniform(String name) {
		var passed = inputs.passed.get(name);
		if (passed != null) {
			return stage == Stage.VERTEX ? passed : new Inputs.Value(passed.type(), handedOn(name, passed.type()));
		}
		if (name.equals("alphaTestRef")) {
			return new Inputs.Value("float", limit());
		}
		return inputs.everywhere.getOrDefault(name, VALUES.get(name));
	}

	private static Item calculated(Item item, Inputs.Value value) {
		return variable("", item.typeName(), item.name(), "= " + Type.convert(value.expression(), value.type(), item.typeName()));
	}

	private static String passName(Stage reader, String name) {
		return "iris_pass" + reader.ordinal() + "_" + name;
	}

	/**
	 * Declares what the vertex shader calculated for this stage.
	 * @return how to read it
	 */
	private String handedOn(String name, String type) {
		String link = passName(stage, name);
		if (!declared.containsKey(link)) {
			put(variable("flat in", type, link, stage == Stage.FRAGMENT ? "" : "[]"));
		}
		return stage == Stage.FRAGMENT ? link : link + (stage == Stage.CONTROL ? "[gl_InvocationID]" : "[0]");
	}

	private void addOutput(Item item, Link link) {
		String name = item.name();
		if (stage == Stage.FRAGMENT || stage == Stage.CONTROL) {
			put(qualified(item, without(item.qualifiers(), Set.of("varying", "out")), "out"));
			outputs.put(name, items.size() - 1);
			return;
		}
		var plain = new Item(Item.Kind.VARIABLE, List.of(), item.type(), name, item.rest());
		if (link == null) {
			put(plain);
			return;
		}
		boolean same = item.typeName().equals(link.type) && Token.print(item.array()).equals(link.array);
		if (!same && Type.of(link.type) != null && Type.of(item.typeName()) != null && link.array.isEmpty() && item.array().isEmpty()) {
			// The pack keeps its variable under another name, and at the end it is converted
			String own = "iris_own_" + name;
			renames.put(name, own);
			put(named(plain, own));
			outputs.put(name, put(output(link)));
			casts.put(name, Type.convert(own, item.typeName(), link.type));
			return;
		}
		if (!same) {
			warnings.add(name + " has another type in " + place + " than in the stage behind it");
		}
		var interpolation = new HashSet<>(INTERPOLATIONS);
		interpolation.addAll(List.of("varying", "out"));
		var qualifiers = new ArrayList<>(link.interpolation);
		qualifiers.addAll(without(item.qualifiers(), interpolation));
		outputs.put(name, put(qualified(item, qualifiers, "out")));
	}

	private Item output(Link link) {
		return qualified(variable("", link.type, link.name, (isPerVertex(link) ? "[]" : "") + link.array), link.interpolation, "out");
	}

	private boolean isPerVertex(Link link) {
		return stage == Stage.CONTROL && link.interpolation.stream().noneMatch(token -> token.is("patch"));
	}

	/** The outputs that the pack gave a number itself */
	private Set<Integer> locations(List<Item> pack) {
		var used = new HashSet<Integer>();
		for (var item : pack) {
			if (stage == Stage.FRAGMENT && isOutput(item) && location(item) >= 0) {
				reserve(used, location(item), item);
			}
		}
		return used;
	}

	/** An array needs one for each of its elements. */
	private static void reserve(Set<Integer> used, int location, Item item) {
		for (int i = 0; i < Math.max(1, size(item.array())); i++) {
			used.add(location + i);
		}
	}

	private static int location(Item item) {
		var qualifiers = item.qualifiers();
		for (int i = 0; i + 2 < qualifiers.size(); i++) {
			if (qualifiers.get(i).is("location")) {
				return number(qualifiers.get(i + 2).text());
			}
		}
		return -1;
	}

	/** Without one the driver may choose, so outColor3 gets 3 and everything else the next one that is free. */
	private static Item withLocation(Item item, Set<Integer> used) {
		if (!isOutput(item) || location(item) >= 0) {
			return item;
		}
		String name = item.name();
		int digits = name.length();
		while (Lexer.isDigit(name.charAt(digits - 1))) {
			digits--;
		}
		int location = digits < name.length() ? number(name.substring(digits)) : 0;
		while (used.contains(location)) {
			location++;
		}
		reserve(used, location, item);
		var qualifiers = new ArrayList<>(tokens("layout(location = " + location + ")"));
		qualifiers.addAll(item.qualifiers());
		return new Item(item.kind(), qualifiers, item.type(), name, item.rest());
	}

	// Following the names from main()

	private String write(Map<String, Link> wanted, Collection<String> extensions, Shader shader) {
		if (!functions.contains("main")) {
			throw new PackException("There is no main() in " + place);
		}
		reach("main");
		for (int i = 0; i < items.size(); i++) {
			boolean output = items.get(i).kind() == Item.Kind.BLOCK && items.get(i).storage().equals("out");
			if (items.get(i).kind() == Item.Kind.OTHER || output) {
				reach(i);
			}
		}
		drain();
		casts.forEach((name, value) -> {
			if (written.get(declared.get(renames.get(name)).getFirst()) != null) {
				reach(outputs.get(name));
				assign(name, value, behind);
			}
		});
		for (var link : wanted.values()) {
			handOn(link);
		}
		drain();
		var main = new ArrayList<Token>();
		if (isRepeated()) {
			rewrite(Arrays.asList(inputs.main), main);
		} else {
			main.addAll(spaced("iris_main();"));
		}
		var test = new ArrayList<Token>();
		if (declared.containsKey("iris_FragData0") && written.get(declared.get("iris_FragData0").getFirst()) != null) {
			alphaTest(test);
		}
		drain();
		for (int i = 0; i < written.size(); i++) {
			if (written.get(i) != null) {
				report(written.get(i), shader);
			}
		}
		if (stage == Stage.FRAGMENT && inputs.depthFirst && isRepeatable()) {
			shader.depthFragment = print(extensions, main, test, true);
		}
		return print(extensions, main, test, false);
	}

	/** Whether nothing happens if the fragment shader runs once more before, and it still throws away the same pixels */
	private boolean isRepeatable() {
		for (var item : written) {
			if (item == null) {
				continue;
			}
			if (item.kind() == Item.Kind.BLOCK && item.storage().equals("buffer") && !item.has("readonly")
					|| item.kind() == Item.Kind.VARIABLE && item.storage().equals("uniform") && DRAWN_TO.matcher(item.name()).matches()) {
				return false;
			}
			for (var token : item.rest()) {
				if (token.isName()
						&& (token.text().startsWith("imageStore") || token.text().startsWith("imageAtomic")
								|| token.text().startsWith("atomic"))
						&& !functions.contains(token.text())) {
					return false;
				}
			}
		}
		return true;
	}

	private boolean isRepeated() {
		return stage == Stage.VERTEX && inputs.main != null;
	}

	private void alphaTest(List<Token> out) {
		if (alphaTest.operator() == null) {
			return;
		}
		rewrite(spaced(alphaTest.operator().isEmpty() ? "discard;"
				: "if (!(iris_FragData0.a " + alphaTest.operator() + " " + limit() + ")) discard;"), out);
	}

	/** Makes sure that the stage behind this one finds something where it looks. */
	private void handOn(Link link) {
		Integer index = outputs.get(link.name);
		if (index == null) {
			index = put(output(link));
		} else if (written.get(index) != null) {
			return;
		}
		reach(index);
		String name = link.name + (isPerVertex(link) ? "[gl_InvocationID]" : "");
		String start = "iris_pass";
		if (link.name.startsWith(start)) {
			String passed = link.name.substring(link.name.indexOf('_', start.length()) + 1);
			var value = inputs.passed.get(passed);
			assign(name, stage == Stage.VERTEX ? value.expression() : handedOn(passed, value.type()), before);
		} else if (Type.of(link.type) == null && !link.type.startsWith("mat")) {
			warnings.add("Nobody writes " + link.name + " for the stage behind " + place);
		} else if (link.array.isEmpty()) {
			assign(name, link.type + "(0)", before);
		} else {
			before.addAll(spaced("for (int i = 0; i < " + name + ".length(); i++) " + name + "[i] = " + link.type + "(0);"));
		}
	}

	/** The target is meant as it is, even if the pack now has another name for its own variable. */
	private void assign(String target, String value, List<Token> out) {
		out.addAll(spaced(target + " ="));
		rewrite(spaced(value), out);
		out.add(new Token(Token.SYMBOL, ";", Token.NONE));
	}

	private void reach(String name) {
		var known = declared.get(name);
		if (known != null) {
			for (int index : known) {
				reach(index);
			}
		} else {
			declare(name);
		}
	}

	private void reach(int index) {
		if (written.get(index) == null) {
			written.set(index, items.get(index));
			open.add(index);
		}
	}

	private void drain() {
		while (!open.isEmpty()) {
			int index = open.poll();
			var item = items.get(index);
			localConstants.clear();
			for (var token : item.qualifiers()) {
				if (token.isName() && declared.containsKey(token.text())) {
					reach(token.text());
				}
			}
			written.set(index, new Item(item.kind(), item.qualifiers(), rewrite(item.type()), item.name(), rewrite(item.rest())));
		}
	}

	/** What this stage reads from the one before */
	private Map<String, Link> links() {
		var links = new LinkedHashMap<String, Link>();
		for (var item : written) {
			if (item == null || item.kind() != Item.Kind.VARIABLE || !item.storage().equals("in") || isBuiltIn(item)
					|| stage == Stage.VERTEX) {
				continue;
			}
			var array = item.array();
			if (stage != Stage.FRAGMENT && !item.has("patch") && !array.isEmpty()) {
				array = array.subList(Item.close(array, 0) + 1, array.size());
			}
			links.put(item.name(), new Link(item.name(), item.typeName(), Token.print(array),
					item.qualifiers().stream().filter(token -> INTERPOLATIONS.contains(token.text())).toList()));
		}
		return links;
	}

	private void report(Item item, Shader shader) {
		String storage = item.storage();
		var layout = new StringBuilder();
		for (int i = 0; i < item.qualifiers().size(); i++) {
			if (item.qualifiers().get(i).is("layout")) {
				int end = Item.close(item.qualifiers(), i);
				Token.print(layout, item.qualifiers(), i, end + 1);
				i = end;
			}
		}
		if (item.kind() == Item.Kind.BLOCK && (storage.equals("uniform") || storage.equals("buffer"))) {
			shader.add(new Shader.Uniform(storage, item.typeName(), 1, layout.toString().trim()));
		} else if (item.kind() == Item.Kind.VARIABLE && storage.equals("uniform")) {
			shader.add(new Shader.Uniform(item.typeName(), item.name(), size(item.array()), layout.toString().trim()));
		} else if (stage == Stage.FRAGMENT && isOutput(item)) {
			int count = item.array().isEmpty() ? 1 : size(item.array());
			for (int i = 0; i < count; i++) {
				shader.outputs.add(location(item) + i);
			}
		}
	}

	private static int size(List<Token> array) {
		if (array.isEmpty()) {
			return 1;
		}
		return array.size() == 3 && array.get(1).kind() == Token.NUMBER ? number(array.get(1).text()) : 0;
	}

	// Rewriting

	private String renamed(String name, boolean call) {
		if (call) {
			return functions.contains(name) && (Legacy.isModernFunction(name) || Legacy.isReserved(name)) ? "iris_renamed_" + name : name;
		}
		String other = renames.get(name);
		return other != null ? other : Legacy.isReserved(name) ? "iris_renamed_" + name : name;
	}

	private List<Token> rewrite(List<Token> in) {
		if (in.isEmpty()) {
			return in;
		}
		var out = new ArrayList<Token>(in.size() + 16);
		rewrite(in, out);
		return out;
	}

	private void rewrite(List<Token> in, List<Token> out) {
		rewrite(in, 0, in.size(), out, 0);
	}

	private void name(String name, int gap, List<Token> out) {
		out.add(new Token(Token.NAME, name, gap));
		reach(name);
	}

	private void rewrite(List<Token> in, int from, int to, List<Token> out, int depth) {
		if (depth > DEEPEST) {
			throw new PackException("Too many calls inside each other in " + place);
		}
		for (int i = from; i < to; i++) {
			var token = in.get(i);
			if (!token.isName()) {
				out.add(token);
				continue;
			}
			String name = token.text();
			var next = i + 1 < to ? in.get(i + 1) : null;
			boolean call = next != null && next.is("(");
			if (i > from && in.get(i - 1).is(".")) {
				out.add(!call && Legacy.isReserved(name) ? new Token(Token.NAME, "iris_renamed_" + name, token.gap()) : token);
			} else if (name.startsWith("gl_")) {
				i = old(in, i, to, out, depth);
			} else if (name.equals("const") && version < 420 && !staysConstant(in, i + 1, to)) {
				continue;
			} else if (!call) {
				// A word like "sample" in front of a name is what it is by now
				String other = next != null && next.isName() ? name : renamed(name, false);
				if (other.equals(name)) {
					out.add(token);
					reach(name);
				} else {
					name(other, token.gap(), out);
				}
			} else if (functions.contains(name)) {
				name(renamed(name, true), token.gap(), out);
			} else if (name.equals("ftransform")) {
				out.add(new Token(Token.SYMBOL, "(", token.gap()));
				rewrite(FTRANSFORM, 0, FTRANSFORM.size(), out, depth + 1);
				out.add(CLOSE);
				i += 2;
			} else if (name.equals("EmitVertex") && stage == Stage.GEOMETRY) {
				name("iris_EmitVertex", token.gap(), out);
			} else if (Legacy.function(name) == null) {
				out.add(token);
				reach(name);
				if (name.equals("fract") && stage == Stage.VERTEX && isWaterWave(in, i + 2, to)) {
					// Iris repairs the waves of some packs with this, they would tear at the borders of blocks
					out.addAll(WATER_WAVE);
					i += WATER_WAVE.size();
				}
			} else if (Legacy.isShadow(name)) {
				int end = Math.min(Item.close(in, i + 1), to);
				out.add(new Token(Token.NAME, "vec4", token.gap()));
				out.add(OPEN);
				out.add(new Token(Token.NAME, Legacy.function(name), Token.NONE));
				rewrite(in, i + 1, end, out, depth + 1);
				out.add(CLOSE);
				out.add(CLOSE);
				i = end;
			} else {
				out.add(new Token(Token.NAME, Legacy.function(name), token.gap()));
			}
		}
	}

	private static boolean isWaterWave(List<Token> in, int at, int to) {
		String[] wave = {"worldpos", ".", "y", "+", "0.001", ")"};
		for (int i = 0; i < wave.length; i++) {
			if (at + i >= to || !in.get(at + i).is(wave[i])) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Before GLSL 4.20 a "const" needs a value that the compiler knows. Many packs also write it for values that just do not change.
	 *
	 * @param at behind the "const"
	 */
	private boolean staysConstant(List<Token> in, int at, int to) {
		var names = new ArrayList<String>();
		boolean constant = true;
		boolean value = false;
		boolean parameter = true;
		int depth = 0;
		for (int i = at + 1; i < to; i++) {
			var token = in.get(i);
			if (token.kind() == Token.SYMBOL) {
				switch (token.text()) {
					case "(", "[", "{" -> depth++;
					case ")", "]", "}" -> depth--;
					case "=" -> {
						value |= depth == 0;
						parameter = false;
					}
					case "," -> value &= depth > 0;
					default -> {
					}
				}
				if (depth < 0 || token.is(";")) {
					break;
				}
			} else if (token.isName() && !value && depth == 0) {
				names.add(token.text());
			} else if (token.isName() && value && !in.get(i - 1).is(".")) {
				boolean call = i + 1 < to && in.get(i + 1).is("(");
				String name = token.text();
				constant &= call ? !functions.contains(name) && Legacy.function(name) == null && !Legacy.isModernFunction(name)
						: localConstants.contains(name) || constants.contains(name) || name.equals("true") || name.equals("false")
								|| Type.of(name) != null
								|| name.startsWith("gl_Max") || name.startsWith("mat");
			}
		}
		if (parameter) {
			return true;
		}
		if (constant) {
			localConstants.addAll(names);
		} else {
			names.forEach(localConstants::remove);
		}
		return constant;
	}

	/**
	 * Replaces a name that begins with gl_.
	 * @return the last token that was used for it
	 */
	private int old(List<Token> in, int i, int to, List<Token> out, int depth) {
		var token = in.get(i);
		String name = token.text();
		switch (name) {
			case "gl_FragColor" -> {
				name(fragmentArray ? "iris_FragData" : "iris_FragData0", token.gap(), out);
				if (fragmentArray) {
					out.addAll(tokens("[0]"));
				}
				return i;
			}
			case "gl_FragData" -> {
				name(fragmentArray ? "iris_FragData" : "iris_FragData" + number(in.get(i + 2).text()), token.gap(), out);
				return fragmentArray ? i : i + 3;
			}
			case "gl_TexCoord", "gl_FrontColor", "gl_BackColor", "gl_FrontSecondaryColor", "gl_BackSecondaryColor", "gl_FogFragCoord",
					"gl_ClipVertex" -> {
				name("iris_" + name.substring(3), token.gap(), out);
				return i;
			}
			case "gl_Color", "gl_SecondaryColor" -> {
				if (stage == Stage.FRAGMENT) {
					name("iris_Front" + name.substring(3), token.gap(), out);
					return i;
				}
			}
			case "gl_Fog" -> {
				for (int k = 0; k < FOG_VALUES.length && i + 2 < to; k += 2) {
					if (in.get(i + 2).is(FOG_VALUES[k])) {
						out.add(new Token(Token.SYMBOL, "(", token.gap()));
						rewrite(tokens(FOG_VALUES[k + 1]), out);
						out.add(CLOSE);
						return i + 2;
					}
				}
			}
			case "gl_TextureMatrix" -> {
				if (hasNumber(in, i, to)) {
					name += "[" + number(in.get(i + 2).text()) + "]";
					i += 3;
				} else {
					// Nobody knows which one, so all of them have to be there
					out.addAll(tokens("mat4[8]("));
					for (int k = 0; k < 8; k++) {
						out.addAll(k == 0 ? List.of() : tokens(","));
						rewrite(value("gl_TextureMatrix[" + k + "]"), 0, value("gl_TextureMatrix[" + k + "]").size(), out, depth + 1);
					}
					out.add(CLOSE);
					return i;
				}
			}
			default -> {
			}
		}
		var value = Legacy.isBuiltIn(name) ? null : value(name);
		if (value == null) {
			if (declared.containsKey(name)) {
				reach(name);
			} else if (!Legacy.isBuiltIn(name)) {
				warnings.add(name + " in " + place + " does not exist any more");
			}
			out.add(token);
			return i;
		}
		out.add(new Token(Token.SYMBOL, "(", token.gap()));
		rewrite(value, 0, value.size(), out, depth + 1);
		out.add(CLOSE);
		return i;
	}

	/** What stands for an old name in this stage, or null */
	private List<Token> value(String name) {
		return values.computeIfAbsent(name, any -> {
			var value = stage == Stage.VERTEX ? inputs.vertex.get(name) : null;
			if (value == null) {
				value = inputs.everywhere.get(name);
			}
			if (value == null && stage == Stage.VERTEX) {
				value = name.equals("gl_MultiTexCoord3") ? middleOfSprite() : null;
				value = value == null ? VERTEX_VALUES.get(name) : value;
			}
			if (value == null) {
				value = VALUES.get(name);
			}
			if (value == null) {
				return null;
			}
			String type = TYPES.getOrDefault(name, value.type());
			return type.equals(value.type()) ? Arrays.asList(value.tokens()) : tokens(Type.convert(value.expression(), value.type(), type));
		});
	}

	/** Very old packs know mc_midTexCoord under the number of its texture unit. */
	private Inputs.Value middleOfSprite() {
		if (!inputs.kept.contains("mc_midTexCoord")) {
			return inputs.vertex.get("mc_midTexCoord");
		}
		if (declared.containsKey("mc_midTexCoord")) {
			return null;
		}
		put(variable("in", "vec4", "mc_midTexCoord", ""));
		return new Inputs.Value("vec4", "mc_midTexCoord");
	}

	private String limit() {
		if (!Float.isNaN(alphaTest.limit())) {
			return String.valueOf(alphaTest.limit());
		}
		if (!inputs.passed.containsKey(AlphaTest.VERTEX_ALPHA)) {
			throw new IllegalArgumentException("This alpha test needs inputs that pass on " + AlphaTest.VERTEX_ALPHA);
		}
		return stage == Stage.VERTEX ? inputs.passed.get(AlphaTest.VERTEX_ALPHA).expression() : handedOn(AlphaTest.VERTEX_ALPHA, "float");
	}

	// Printing

	/** @param depthOnly turns the outputs into variables that nobody reads */
	private String print(Collection<String> extensions, List<Token> main, List<Token> test, boolean depthOnly) {
		var out = new StringBuilder(1 << 14).append("#version ").append(version).append(" core\n");
		if (invariant) {
			// NVIDIA does not take "invariant gl_Position;" behind the first use of it
			out.append("#pragma STDGL invariant(all)\n");
		}
		for (var extension : extensions) {
			if (!OLD_EXTENSIONS.contains(extension.split("[ :]")[0])) {
				out.append("#extension ").append(extension).append('\n');
			}
		}
		boolean wrapped = isRepeated() || stage != Stage.GEOMETRY && !(before.isEmpty() && behind.isEmpty());
		for (int i = 0; i < items.size(); i++) {
			int late = items.size() - last;
			int index = i < first ? i : i < first + late ? i - first + last : i - late;
			var item = written.get(index);
			if (item == null) {
				continue;
			}
			boolean isMain = item.kind() == Item.Kind.FUNCTION && item.name().equals("main");
			out.append('\n');
			print(out, depthOnly && isOutput(item) ? List.of() : item.qualifiers());
			print(out, item.type());
			if (item.name() != null) {
				out.append(' ').append(isMain && wrapped ? "iris_main" : item.name());
			}
			if (isMain) {
				printMain(out, item.rest(), test);
			} else {
				print(out, item.rest());
			}
			if (item.kind() != Item.Kind.FUNCTION) {
				out.append(';');
			}
		}
		if (stage == Stage.GEOMETRY) {
			out.append("\nvoid iris_EmitVertex() {");
			print(out, before);
			print(out, behind);
			out.append(" EmitVertex(); }");
		} else if (wrapped) {
			out.append("\nvoid main() {");
			print(out, before);
			print(out, main);
			print(out, behind);
			out.append(" }");
		}
		return out.append('\n').toString();
	}

	private static void print(StringBuilder out, List<Token> tokens) {
		Token.print(out, tokens, 0, tokens.size());
	}

	private void printMain(StringBuilder out, List<Token> code, List<Token> test) {
		int open = Item.close(code, 0) + 1;
		Token.print(out, code, 0, open + 1);
		for (int index : isRepeated() ? attributes : List.<Integer>of()) {
			var attribute = written.get(index);
			if (attribute != null) {
				out.append(' ').append(attribute.name());
				print(out, attribute.rest());
				out.append(';');
			}
		}
		Token.print(out, code, open + 1, code.size() - 1);
		print(out, test);
		out.append(" }");
	}
}
