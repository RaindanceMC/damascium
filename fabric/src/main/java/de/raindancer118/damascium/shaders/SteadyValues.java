package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Packs like to work out once per corner what is the same for the whole picture, like where the sun is, and hand it on to every pixel. With
 * four corners for the screen that is right. Terrain has more corners than pixels sometimes, and for each of them the graphics card has to
 * keep these numbers until the triangle is drawn. A pixel finds them faster on its own.
 *
 * <p>Moves are only what main() of the vertex shader sets once, always, and from nothing but uniforms and constants. See
 * docs/proof/shading.md, 19.
 */
final class SteadyValues {
	private static final Set<String> WRITES = Set.of("=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=", "++", "--");
	private static final Set<String> STATEMENT_STARTS = Set.of(";", "{", "}");
	private static final Set<String> WORDS = Set.of("if", "else", "return", "true", "false", "const", "in", "void", "highp", "mediump",
			"lowp", "precise");
	/** Everything of GLSL that finds the same in both stages, without looking at anything but its arguments. */
	private static final Set<String> FUNCTIONS = Set.of("radians", "degrees", "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh",
			"tanh", "pow", "exp", "log", "exp2", "log2", "sqrt", "inversesqrt", "abs", "sign", "floor", "ceil", "trunc", "round",
			"roundEven", "fract", "mod", "min", "max", "clamp", "mix", "step", "smoothstep", "length", "distance", "dot", "cross",
			"normalize", "faceforward", "reflect", "refract", "matrixCompMult", "outerProduct", "transpose", "inverse", "determinant",
			"lessThan", "lessThanEqual", "greaterThan", "greaterThanEqual", "equal", "notEqual", "any", "all", "not");
	/** In front of what comes along, as the fragment shader may use its name for something else. */
	private static final String OWN = "ofCorner";
	/** Beyond this it is cheaper to hand it on. */
	private static final int MOST_TOKENS = 400;

	/**
	 * What main() sets a variable to.
	 *
	 * @param type of a variable that belongs to main() itself, null for one of the whole stage
	 * @param at where that stands in main()
	 */
	private record Definition(List<Token> type, List<Token> value, int at) {}

	private final Map<String, List<Item>> corners = new HashMap<>();
	private final Map<String, List<Item>> pixels = new HashMap<>();
	private final List<List<Token>> functions = new ArrayList<>();
	private List<Token> main = List.of();
	private final boolean hasOutParameters;
	/** What the fragment shader needs in front of the moved values, each behind everything that it needs itself. */
	private final List<Item> along = new ArrayList<>();
	private final Map<String, String> renamed = new HashMap<>();
	/** The names that are taken care of. */
	private final Set<String> here = new HashSet<>();
	/** Those that are looked into right now, so that no function waits for itself. */
	private final Set<String> open = new HashSet<>();

	private SteadyValues(List<Item> corners, List<Item> pixels) {
		for (var item : corners) {
			register(this.corners, item);
			if (item.kind() == Item.Kind.FUNCTION) {
				functions.add(item.rest());
				main = item.name().equals("main") ? item.rest() : main;
			}
		}
		pixels.forEach(item -> register(this.pixels, item));
		hasOutParameters = functions.stream().anyMatch(code -> code.subList(0, Item.close(code, 0)).stream()
				.anyMatch(token -> token.is("out") || token.is("inout")));
	}

	private static void register(Map<String, List<Item>> items, Item item) {
		if (item.name() != null) {
			items.computeIfAbsent(item.name(), any -> new ArrayList<>(1)).add(item);
		}
	}

	/**
	 * @param corners what the vertex shader declares
	 * @param pixels what the fragment shader declares
	 * @return what the fragment shader declares instead
	 */
	static List<Item> move(List<Item> corners, List<Item> pixels) {
		var values = new SteadyValues(corners, pixels);
		var moved = new ArrayList<Item>();
		for (var item : pixels) {
			var value = values.isHandedOn(item) ? values.definition(item.name()) : null;
			int before = values.along.size();
			var renamedBefore = Set.copyOf(values.renamed.keySet());
			var hereBefore = Set.copyOf(values.here);
			if (value != null && values.take(value.value, value.at, Set.of())) {
				moved.addAll(values.along.subList(before, values.along.size()));
				moved.add(new Item(Item.Kind.VARIABLE, List.of(), item.type(), item.name(), values.set(value.value)));
			} else {
				values.along.subList(before, values.along.size()).clear();
				values.renamed.keySet().retainAll(renamedBefore);
				values.here.retainAll(hereBefore);
				moved.add(item);
			}
		}
		return moved;
	}

	private boolean isHandedOn(Item item) {
		if (item.kind() != Item.Kind.VARIABLE || !item.has("flat") || item.isBuiltIn() || Type.of(item.typeName()) == null) {
			return false;
		}
		var others = corners.getOrDefault(item.name(), List.of());
		return item.array().isEmpty() && pixels.get(item.name()).size() == 1 && others.size() == 1
				&& others.getFirst().kind() == Item.Kind.VARIABLE && others.getFirst().typeName().equals(item.typeName())
				&& others.getFirst().array().isEmpty();
	}

	/** @return null unless there is exactly one statement that sets the variable, and main() always gets there */
	private Definition definition(String name) {
		Definition found = null;
		for (var code : functions) {
			int depth = 0;
			for (int i = 0; i < code.size(); i++) {
				var token = code.get(i);
				depth += token.is("{") ? 1 : token.is("}") ? -1 : 0;
				if (!isVariable(code, i, name)) {
					continue;
				}
				int behind = behindParts(code, i);
				boolean isWritten = WRITES.contains(code.get(behind).text()) || code.get(i - 1).is("++") || code.get(i - 1).is("--");
				if (!isWritten) {
					if (hasOutParameters && isWholeArgument(code, i, behind)) {
						return null;
					}
					continue;
				}
				if (found != null || code != main || depth != 1 || behind != i + 1 || !code.get(behind).is("=")) {
					return null;
				}
				boolean isDeclared = Type.of(code.get(i - 1).text()) != null;
				int start = isDeclared ? i - 1 : i;
				if (!STATEMENT_STARTS.contains(code.get(start - 1).text())) {
					return null;
				}
				found = new Definition(isDeclared ? List.of(code.get(i - 1)) : null, code.subList(behind + 1, end(code, behind)), i);
			}
		}
		return found;
	}

	/** Whether this is the name itself, and not the part of something else with a dot in front. */
	private static boolean isVariable(List<Token> code, int i, String name) {
		return code.get(i).isName() && code.get(i).is(name) && i > 0 && !code.get(i - 1).is(".");
	}

	/** Behind everything like ".xyz" and "[1]" that follows a name. */
	private static int behindParts(List<Token> code, int name) {
		int i = name + 1;
		while (code.get(i).is(".") || code.get(i).is("[")) {
			i = code.get(i).is(".") ? i + 2 : Item.close(code, i) + 1;
		}
		return i;
	}

	private static boolean isWholeArgument(List<Token> code, int name, int behind) {
		return (code.get(name - 1).is("(") || code.get(name - 1).is(",")) && (code.get(behind).is(")") || code.get(behind).is(","));
	}

	private static int end(List<Token> code, int from) {
		int i = from;
		while (!code.get(i).is(";")) {
			i++;
		}
		return i;
	}

	/**
	 * Brings everything along that the code needs.
	 *
	 * @param at where it stands in main(). What is set behind that does not count
	 * @param own the variables of the function that the code belongs to
	 * @return false if it needs something that the fragment shader cannot find
	 */
	private boolean take(List<Token> code, int at, Set<String> own) {
		for (int i = 0; i < code.size(); i++) {
			var token = code.get(i);
			String name = token.text();
			if (!token.isName() || own.contains(name) || i > 0 && code.get(i - 1).is(".") || here.contains(name)) {
				continue;
			}
			if (!corners.containsKey(name) && (WORDS.contains(name) || FUNCTIONS.contains(name) || isType(name))) {
				continue;
			}
			if (!open.add(name)) {
				return false;
			}
			boolean isTaken = take(name, at);
			open.remove(name);
			if (!isTaken) {
				return false;
			}
			here.add(name);
		}
		return along.stream().mapToInt(item -> item.rest().size()).sum() + code.size() <= MOST_TOKENS;
	}

	private static boolean isType(String name) {
		return Type.of(name) != null || name.startsWith("mat") && name.length() <= 6;
	}

	private boolean take(String name, int at) {
		var definition = definition(name);
		if (definition != null) {
			var declared = corners.get(name);
			var type = definition.type;
			if (type == null && declared != null && declared.size() == 1 && declared.getFirst().array().isEmpty()) {
				type = declared.getFirst().type();
			}
			return type != null && definition.at < at && take(definition.value, definition.at, Set.of())
					&& bring(new Item(Item.Kind.VARIABLE, List.of(), type, name, set(definition.value)));
		}
		var items = corners.get(name);
		if (items == null) {
			return false;
		}
		var storage = items.getFirst().storage();
		if (isEverWritten(name, storage.equals("uniform") || storage.equals("const"))) {
			return false;
		}
		for (var item : items) {
			if (item.isFunction() ? !takeFunction(item) : items.size() > 1 || !takeVariable(item)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Also true for one that some function has itself under the same name.
	 *
	 * @param isFixed whether GLSL allows nobody to write to it, so that "mat3(name)" can only read it
	 */
	private boolean isEverWritten(String name, boolean isFixed) {
		for (var code : functions) {
			for (int i = 1; i < code.size(); i++) {
				if (!isVariable(code, i, name)) {
					continue;
				}
				int behind = behindParts(code, i);
				boolean isGivenAway = isFixed ? isType(code.get(i - 1).text()) : hasOutParameters && isWholeArgument(code, i, behind);
				if (isGivenAway || WRITES.contains(code.get(behind).text()) || code.get(i - 1).is("++") || code.get(i - 1).is("--")) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean takeFunction(Item function) {
		var code = function.rest();
		if (code.stream().anyMatch(token -> token.is("for") || token.is("while") || token.is("out") || token.is("inout"))
				|| !isType(function.typeName())) {
			return false;
		}
		var own = new HashSet<String>();
		for (int i = 1; i < code.size(); i++) {
			if (code.get(i).isName() && isType(code.get(i - 1).text())) {
				own.add(code.get(i).text());
			}
		}
		// What main() sets on the way is another thing in here
		return take(code, -1, own)
				&& bring(new Item(function.kind(), List.of(), function.type(), function.name(), renamed(code)));
	}

	private boolean takeVariable(Item item) {
		if (item.kind() != Item.Kind.VARIABLE || !isType(item.typeName())) {
			return false;
		}
		if (item.storage().equals("uniform")) {
			return takeUniform(item);
		}
		boolean isSet = item.rest().stream().anyMatch(token -> token.is("="));
		return isSet && (item.storage().isEmpty() || item.storage().equals("const")) && take(item.rest(), -1, Set.of())
				&& bring(new Item(Item.Kind.VARIABLE, item.qualifiers(), item.type(), item.name(), renamed(item.rest())));
	}

	/** It has to keep its name. The translation leaves out one that is declared twice. */
	private boolean takeUniform(Item item) {
		for (var other : pixels.getOrDefault(item.name(), List.of())) {
			if (!other.storage().equals("uniform") || !other.typeName().equals(item.typeName())) {
				return false;
			}
		}
		along.add(item);
		return true;
	}

	private boolean bring(Item item) {
		String other = OWN + item.name();
		if (pixels.containsKey(other) || corners.containsKey(other)) {
			return false;
		}
		renamed.put(item.name(), other);
		along.add(item.named(other));
		return true;
	}

	private List<Token> set(List<Token> value) {
		var code = new ArrayList<>(Lexer.spaced("="));
		code.addAll(renamed(value));
		return code;
	}

	private List<Token> renamed(List<Token> code) {
		var other = new ArrayList<Token>(code.size());
		for (int i = 0; i < code.size(); i++) {
			var token = code.get(i);
			String name = token.isName() && (i == 0 || !code.get(i - 1).is(".")) ? renamed.get(token.text()) : null;
			other.add(name == null ? token : token.named(name));
		}
		return other;
	}
}
