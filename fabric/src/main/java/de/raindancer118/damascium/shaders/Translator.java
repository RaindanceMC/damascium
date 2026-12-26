// The rules follow Iris (pipeline.transform, LGPL-3.0, https://github.com/IrisShaders/Iris), but work on tokens instead of a syntax tree.
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns one stage of a program into core profile GLSL. It starts at main() and only writes down what can be reached from there, see
 * {@link Declarations}. The last stage comes first, so that the ones before know what it reads.
 *
 * <p>This class decides what becomes of the uniforms, inputs and outputs of the pack, and fits the stages together. {@link StageValues}
 * knows what stands for the names of the game, {@link Rewriter} goes through the code, and {@link StageText} prints the result.
 */
final class Translator {
	/** A value that a stage reads from the one before. For stages that see several vertices the array over them is left out. */
	private record Link(String name, String type, String array, List<Token> interpolation) {}

	/**
	 * What the fragment shader has to know about the vertex shader right in front of it.
	 *
	 * @param colors under which names it hands on the color of a corner, if {@link Inputs#tint} knows better
	 * @param declared everything in it, or nothing if it keeps all of its values, see {@link SteadyValues}
	 */
	private record Corners(Set<String> colors, List<Item> declared) {
		static final Corners UNKNOWN = new Corners(Set.of(), List.of());
	}

	private static final int MOST_OUTPUTS = OutputLocations.MOST_OUTPUTS;
	/** The size of the array that takes the outputs of a pack that calculates their numbers. */
	private static final int OUTPUT_ARRAY = 8;
	private static final int MOST_TEX_COORDS = 8;
	private static final Set<String> INTERPOLATIONS = Set.of("flat", "smooth", "noperspective", "centroid", "sample", "patch");
	/** Variables with these stay what they are, the empty one is for those without any. */
	private static final Set<String> PLAIN_STORAGES = Set.of("", "const", "shared", "buffer");
	private static final String FOG = "uniform float iris_FogDensity; uniform float iris_FogStart; uniform float iris_FogEnd; uniform vec4 iris_FogColor;";
	/** What old stages hand on without declaring it, with "in" or "out" in front. */
	private static final String COLORS = "%1$s vec4 iris_FrontColor; %1$s vec4 iris_FrontSecondaryColor; %1$s float iris_FogFragCoord; %1$s vec4 iris_TexCoord[%2$d];";
	private static final String BACK_COLORS = "vec4 iris_BackColor; vec4 iris_BackSecondaryColor; vec4 iris_ClipVertex;";
	/** Color and depth textures, whose content is another one after the depth was drawn. */
	private static final Pattern DRAWN_TO = Pattern.compile("(color|depth)tex\\d+|gcolor|gdepth(tex)?|gnormal|composite|gaux[1-4]");
	/** Uniforms that Iris knows even if the pack forgets to declare them. */
	private static final List<String> OF_OBJECTS = List.of("entityId", "blockEntityId", "currentRenderedItemId");
	/** The last number before 1. */
	private static final String LAST_DEPTH = "0.99999994";

	private final Stage stage;
	private final String place;
	private final Preprocessor.Result source;
	private final Inputs inputs;
	private final AlphaTest alphaTest;
	private final Warnings warnings;
	/** What the stage behind this one reads, by name. */
	private final Map<String, Link> wanted;
	private final int version;
	private final Names names;
	private final Declarations declarations = new Declarations();
	private final StageValues values;
	private final Rewriter rewriter;
	/** The indices of the outputs in {@link #declarations}. */
	private final Map<String, Integer> outputs = new HashMap<>();
	/** Outputs that need another type than the pack gives them, with the value they get at the end. */
	private final Map<String, String> casts = new LinkedHashMap<>();
	/** Statements before and behind the main() of the pack. */
	private final List<Token> prologue = new ArrayList<>();
	private final List<Token> epilogue = new ArrayList<>();

	private final Corners corners;

	private static List<Token> changed(List<Token> code, Inputs inputs) {
		var changed = inputs.unwanted == null ? code : Statements.without(code, inputs.unwanted);
		changed = inputs.neverEmpty == null ? changed : Lookups.atMost(changed, inputs.neverEmpty, LAST_DEPTH);
		return inputs.reflected == null ? changed : Reflections.scaled(changed, inputs.reflected);
	}

	/** @param texCoords how many of gl_TexCoord the program uses in any stage */
	private Translator(Stage stage, String place, Preprocessor.Result source, Inputs inputs, AlphaTest alphaTest, int texCoords,
			Warnings warnings, Map<String, Link> wanted, Corners corners) {
		this.stage = stage;
		this.place = place;
		this.source = source;
		this.inputs = inputs;
		this.alphaTest = alphaTest;
		this.warnings = warnings;
		this.wanted = wanted;
		this.corners = corners;
		version = version(source.version());
		boolean outputArray = elements(source.tokens(), "gl_FragData") > MOST_OUTPUTS;
		var pack = Item.parse(stage == Stage.FRAGMENT ? changed(source.tokens(), inputs) : source.tokens(), place);
		if (stage == Stage.FRAGMENT && !corners.declared.isEmpty()) {
			pack = SteadyValues.move(corners.declared, pack);
		}
		names = new Names(pack, place);
		values = new StageValues(stage, place, inputs, alphaTest, declarations);
		rewriter = new Rewriter(stage, place, version, outputArray, names, declarations, values, warnings);
		for (var item : Item.parse(Lexer.list(prelude(texCoords, outputArray)), place)) {
			declare(item, false);
		}
		for (var item : inputs.declarations) {
			declare(item, false);
		}
		declarations.beginPack();
		for (var name : OF_OBJECTS) {
			if (pack.stream().noneMatch(item -> name.equals(item.name()))) {
				declareVariable(Item.variable("uniform", "int", name, ""), true);
			}
		}
		for (var item : stage == Stage.FRAGMENT ? OutputLocations.assign(pack) : pack) {
			declare(item, true);
		}
		declarations.endPack();
	}

	/**
	 * Translates all stages of a program or a single compute shader.
	 *
	 * @param sources by {@link Stage}, null for the ones that it does not have
	 */
	static Shader translate(String name, Preprocessor.Result[] sources, Inputs inputs, AlphaTest alphaTest, Warnings warnings) {
		int texCoords = 1;
		for (var source : sources) {
			if (source != null) {
				texCoords = Math.max(texCoords, Math.min(MOST_TEX_COORDS, elements(source.tokens(), "gl_TexCoord")));
			}
		}
		var shader = new Shader();
		var corners = hasOnlyCornersAndPixels(sources) ? corners(sources[Stage.VERTEX.ordinal()].tokens(), inputs, name) : Corners.UNKNOWN;
		Map<String, Link> wanted = Map.of();
		for (int i = sources.length - 1; i >= 0; i--) {
			if (sources[i] != null) {
				var stage = Stage.values()[i];
				var translator = new Translator(stage, name + stage.ending, sources[i], inputs, alphaTest, texCoords, warnings, wanted,
						corners);
				translator.writeTo(shader);
				wanted = translator.links();
			}
		}
		return shader;
	}

	private static Corners corners(List<Token> code, Inputs inputs, String place) {
		return new Corners(inputs.tinted == null ? Set.of() : CornerColors.in(code),
				inputs.manyCorners ? Item.parse(code, place) : List.of());
	}

	private static boolean hasOnlyCornersAndPixels(Preprocessor.Result[] sources) {
		for (var stage : Stage.values()) {
			boolean isNeeded = stage == Stage.VERTEX || stage == Stage.FRAGMENT;
			boolean isThere = stage.ordinal() < sources.length && sources[stage.ordinal()] != null;
			if (isNeeded != isThere) {
				return false;
			}
		}
		return true;
	}

	/** The highest number in brackets behind the name plus one, very much if there is something else in them. */
	private static int elements(List<Token> tokens, String name) {
		int count = 0;
		for (int i = 0; i < tokens.size(); i++) {
			if (tokens.get(i).is(name)) {
				boolean plain = Rewriter.hasIndex(tokens, i, tokens.size());
				count = Math.max(count, plain ? OutputLocations.index(tokens.get(i + 2)) + 1 : Integer.MAX_VALUE);
			}
		}
		return count;
	}

	private int version(String text) {
		int lowest = switch (stage) {
			// gl_PerVertex has other members in 450, so these stages have to agree
			case VERTEX, GEOMETRY -> Math.max(330, inputs.version);
			case CONTROL, EVALUATION -> Math.max(400, inputs.version);
			case COMPUTE -> 430;
			// Only what gives each pixel a color of its own reads the declarations of the inputs here
			default -> inputs.tinted == null ? 330 : Math.max(330, inputs.version);
		};
		try {
			return text == null ? lowest : Math.max(lowest, Integer.parseInt(text.split(" ")[0]));
		} catch (NumberFormatException broken) {
			throw new PackException("Cannot read #version " + text + " in " + place);
		}
	}

	/** Declarations for what old GLSL had built in. */
	private String prelude(int texCoords, boolean outputArray) {
		var text = new StringBuilder(FOG);
		if (stage == Stage.FRAGMENT) {
			text.append(COLORS.formatted("in", texCoords));
			if (outputArray) {
				text.append("layout(location = 0) out vec4 iris_FragData[").append(OUTPUT_ARRAY).append("];");
			}
			for (int i = 0; i < MOST_OUTPUTS && !outputArray; i++) {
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

	// What becomes of the declarations

	private void declare(Item item, boolean fromPack) {
		if (item.isFunction()) {
			declarations.add(item.named(names.ofFunction(item.name())));
		} else if (item.kind() == Item.Kind.VARIABLE) {
			declareVariable(item.named(names.ofVariable(item.name())), fromPack);
		} else {
			declarations.add(item);
		}
	}

	private void declareVariable(Item item, boolean fromPack) {
		String storage = item.storage();
		if (item.isBuiltIn() || PLAIN_STORAGES.contains(storage)) {
			declarations.add(item);
		} else if (declarations.isVariable(item.name())) {
			// Packs declare the same uniform in several files, only some drivers accept that
			return;
		} else if (storage.equals("uniform")) {
			var value = fromPack && item.array().isEmpty() ? values.uniform(item.name()) : null;
			declarations.add(value == null ? item : StageValues.calculated(item, value));
		} else if (isOutput(storage)) {
			declareOutput(item);
		} else if (stage != Stage.VERTEX) {
			boolean flat = stage == Stage.FRAGMENT && Type.isFlat(item.typeName()) && !item.has("flat");
			var qualifiers = item.qualifiersWithout(Set.of("varying", "in", "invariant", flat ? "smooth" : ""));
			declarations.add(item.qualified(qualifiers, flat ? "flat in" : "in"));
			if (fromPack && stage == Stage.FRAGMENT && corners.colors.contains(item.name()) && isColor(item)) {
				tint(item);
			}
		} else if (fromPack && !inputs.kept.contains(item.name())) {
			replaceAttribute(item);
		} else {
			declarations.add(item.qualified(item.qualifiersWithout(Set.of("attribute", "in")), "in"));
		}
	}

	private static boolean isColor(Item item) {
		return item.array().isEmpty() && (item.typeName().equals("vec3") || item.typeName().equals("vec4"));
	}

	/** From now on the name of the pack means the color of the pixel. What comes from the corners gets another one. */
	private void tint(Item corners) {
		String name = corners.name();
		String own = "iris_own_" + name;
		String handedOn = "iris_corner_" + name;
		declarations.add(Item.variable("", corners.typeName(), own, "= " + inputs.tinted.formatted(handedOn)));
		names.renameVariable(name, own);
		names.renameVariable(handedOn, name);
	}

	/** A "varying" goes into the fragment shader and comes out of every other stage. */
	private boolean isOutput(String storage) {
		return storage.equals("out") || storage.equals("varying") && stage != Stage.FRAGMENT;
	}

	private void replaceAttribute(Item item) {
		var value = values.attribute(item.name());
		if (value == null) {
			// MakeUp declares blockEntityId like this
			value = values.uniform(item.name());
		}
		if (value == null) {
			warnings.add("Nobody gives the attribute " + item.name() + " to " + place);
			value = new Inputs.Value(item.typeName(), Type.nothing(item.typeName()));
		}
		declarations.addAttribute(StageValues.calculated(item, value));
	}

	private void declareOutput(Item item) {
		String name = item.name();
		if (stage == Stage.FRAGMENT || stage == Stage.CONTROL) {
			outputs.put(name, declarations.add(item.qualified(item.qualifiersWithout(Set.of("varying", "out")), "out")));
			return;
		}
		var link = wanted.get(name);
		var variable = new Item(Item.Kind.VARIABLE, List.of(), item.type(), name, item.rest());
		if (link == null) {
			declarations.add(variable);
			return;
		}
		boolean same = item.typeName().equals(link.type) && Token.print(item.array()).equals(link.array);
		if (!same && Type.of(link.type) != null && Type.of(item.typeName()) != null && link.array.isEmpty() && item.array().isEmpty()) {
			// The pack keeps its variable under another name, and at the end it is converted
			String own = "iris_own_" + name;
			names.renameVariable(name, own);
			declarations.add(variable.named(own));
			outputs.put(name, declarations.add(output(link)));
			casts.put(name, Type.convert(own, item.typeName(), link.type));
			return;
		}
		if (!same) {
			warnings.add(name + " has another type in " + place + " than in the stage behind it");
		}
		// Only the stage that reads it says how it is blended
		var dropped = new HashSet<>(INTERPOLATIONS);
		dropped.addAll(List.of("varying", "out"));
		var qualifiers = new ArrayList<>(link.interpolation);
		qualifiers.addAll(item.qualifiersWithout(dropped));
		outputs.put(name, declarations.add(item.qualified(qualifiers, "out")));
	}

	private Item output(Link link) {
		return Item.variable("", link.type, link.name, (isPerVertex(link) ? "[]" : "") + link.array).qualified(link.interpolation, "out");
	}

	private boolean isPerVertex(Link link) {
		return stage == Stage.CONTROL && link.interpolation.stream().noneMatch(token -> token.is("patch"));
	}

	// Following the names from main()

	/** Translates what the stage needs and adds it to the program. */
	private void writeTo(Shader shader) {
		if (!names.isFunction("main")) {
			throw new PackException("There is no main() in " + place);
		}
		declarations.need("main");
		if (stage == Stage.VERTEX) {
			inputs.forPixels.forEach(declarations::need);
		}
		declarations.needUnnamed();
		rewriter.rewriteNeeded();
		convertOutputs();
		for (var link : wanted.values()) {
			provide(link);
		}
		rewriter.rewriteNeeded();
		if (stage == Stage.FRAGMENT && inputs.finish != null) {
			finishColor();
		}
		var test = alphaTest();
		rewriter.rewriteNeeded();
		boolean callsPack = stage == Stage.VERTEX ? inputs.main != null
				: stage == Stage.FRAGMENT && (inputs.hidden != null || inputs.leftOut != null);
		var main = callsPack ? ownMain() : Lexer.spaced("iris_main();");
		rewriter.rewriteNeeded();
		declarations.needed().forEach(item -> report(item, shader));
		// The fragment shader was translated before and knows whether its depth can be drawn on its own
		var text = new StageText(stage, version, shader.depthFragment != null, extensions(), declarations, callsPack, prologue, main, test,
				epilogue);
		shader.sources.put(stage, text.print(false));
		if (stage == Stage.FRAGMENT && inputs.depthFirst && isRepeatable()) {
			shader.depthFragment = text.print(true);
		}
	}

	/** What main() does if it calls that of the pack itself. */
	private List<Token> ownMain() {
		var code = stage == Stage.VERTEX ? List.of(inputs.main) : Lexer.spaced(leavingOutMain());
		var main = new ArrayList<Token>();
		rewriter.rewrite(code, main);
		return main;
	}

	/** See {@link Inputs#leftOutIf}. */
	private String leavingOutMain() {
		String main = inputs.hidden == null ? "iris_main();" : hidingMain();
		return inputs.leftOut == null ? main : "if (" + inputs.leftOut + ") discard; " + main;
	}

	/** See {@link Inputs#hiddenIf}. A driver sees by itself that nobody needs what is written over right away. */
	private String hidingMain() {
		var text = new StringBuilder("if (").append(inputs.hidden).append(") { iris_main();");
		for (var item : declarations.needed()) {
			if (item.isOutput()) {
				text.append(' ').append(zero(item.name(), item.typeName(), !item.array().isEmpty()));
			}
		}
		return text.append(" } else { iris_main(); }").toString();
	}

	private static String zero(String name, String type, boolean isArray) {
		return isArray ? "for (int i = 0; i < " + name + ".length(); i++) " + name + "[i] = " + type + "(0);"
				: name + " = " + type + "(0);";
	}

	private Collection<String> extensions() {
		if (stage != Stage.FRAGMENT || inputs.hidden == null) {
			return source.extensions();
		}
		var all = new ArrayList<>(source.extensions());
		all.add("GL_ARB_texture_gather : enable");
		return all;
	}

	private void convertOutputs() {
		casts.forEach((name, value) -> {
			if (declarations.isNeeded(names.ofVariable(name))) {
				declarations.need(outputs.get(name));
				assign(name, value, epilogue);
			}
		});
	}

	/** Makes sure that the stage behind this one finds something where it looks. */
	private void provide(Link link) {
		Integer index = outputs.get(link.name);
		if (index == null) {
			index = declarations.add(output(link));
		} else if (declarations.isNeeded(index)) {
			return;
		}
		declarations.need(index);
		String name = link.name + (isPerVertex(link) ? "[gl_InvocationID]" : "");
		if (StageValues.isHandedOn(link.name)) {
			// Inputs with a main() of their own may only know it afterwards
			boolean isLate = stage == Stage.VERTEX && inputs.main != null;
			assign(name, values.handOn(link.name), isLate ? epilogue : prologue);
		} else if (Type.of(link.type) == null && !link.type.startsWith("mat")) {
			warnings.add("Nobody writes " + link.name + " for the stage behind " + place);
		} else {
			prologue.addAll(Lexer.spaced(zero(name, link.type, !link.array.isEmpty())));
		}
	}

	/** The target is meant as it is, even if the pack now has another name for its own variable. */
	private void assign(String target, String value, List<Token> out) {
		out.addAll(Lexer.spaced(target + " ="));
		rewriter.rewrite(Lexer.spaced(value), out);
		out.add(new Token(Token.SYMBOL, ";", Token.NONE));
	}

	/** See {@link Inputs#finish}. */
	private void finishColor() {
		var color = declarations.needed().stream()
				.filter(item -> item.isOutput() && OutputLocations.of(item) == 0 && item.typeName().equals("vec4")).findFirst();
		color.ifPresent(item -> {
			String name = item.name() + (item.array().isEmpty() ? "" : "[0]");
			assign(name, inputs.finish.formatted(name), epilogue);
		});
	}

	private List<Token> alphaTest() {
		var out = new ArrayList<Token>();
		String operator = alphaTest.operator();
		if (operator != null && declarations.isNeeded("iris_FragData0")) {
			rewriter.rewrite(Lexer.spaced(operator.isEmpty() ? "discard;"
					: "if (!(iris_FragData0.a " + operator + " " + values.alphaLimit() + ")) discard;"), out);
		}
		return out;
	}

	/** What this stage reads from the one before. */
	private Map<String, Link> links() {
		var links = new LinkedHashMap<String, Link>();
		if (stage == Stage.VERTEX) {
			return links;
		}
		for (var item : declarations.needed()) {
			if (item.kind() != Item.Kind.VARIABLE || !item.storage().equals("in") || item.isBuiltIn()) {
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

	/** Whether nothing happens if the fragment shader runs once more before, and it still throws away the same pixels. */
	private boolean isRepeatable() {
		for (var item : declarations.needed()) {
			boolean stores = item.kind() == Item.Kind.BLOCK && item.storage().equals("buffer") && !item.has("readonly");
			boolean readsPicture = item.kind() == Item.Kind.VARIABLE && item.storage().equals("uniform")
					&& DRAWN_TO.matcher(item.name()).matches();
			if (stores || readsPicture || item.rest().stream().anyMatch(this::isStoringFunction)) {
				return false;
			}
		}
		return true;
	}

	private boolean isStoringFunction(Token token) {
		String name = token.text();
		return token.isName() && (name.startsWith("imageStore") || name.startsWith("imageAtomic") || name.startsWith("atomic"))
				&& !names.isFunction(name);
	}

	/** Tells the program about its uniforms, blocks and outputs. */
	private void report(Item item, Shader shader) {
		String storage = item.storage();
		if (item.kind() == Item.Kind.BLOCK && (storage.equals("uniform") || storage.equals("buffer"))) {
			shader.add(new Shader.Uniform(storage, item.typeName(), 1, item.layout()));
		} else if (item.kind() == Item.Kind.VARIABLE && storage.equals("uniform")) {
			shader.add(new Shader.Uniform(item.typeName(), item.name(), item.arraySize(), item.layout()));
		} else if (stage == Stage.FRAGMENT && item.isOutput()) {
			for (int i = 0; i < item.arraySize(); i++) {
				shader.outputs.add(OutputLocations.of(item) + i);
			}
		}
	}
}
