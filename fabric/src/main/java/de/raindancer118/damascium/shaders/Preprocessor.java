package de.raindancer118.damascium.shaders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

/**
 * A C preprocessor that works on the tokens of {@link Unit}, so a file is split only once no matter how many programs include it. Like in
 * Iris #version and #extension move to the top. An #include that is switched off is not opened, Iris wants it to exist anyway.
 */
final class Preprocessor {
	/** A program after the preprocessor. */
	record Result(String version, List<String> extensions, List<Token> tokens) {}

	/** Far beyond any real pack, but reached within a second by one that wants to fill the memory. */
	private static final int MOST_TOKENS = 1 << 22;
	private static final int MOST_STEPS = 1 << 24;
	/** What it costs to include a file, even an empty one. */
	private static final int STEPS_PER_FILE = 1 << 10;
	private static final int DEEPEST = 200;
	/** Holds the place of an empty argument for ##. */
	private static final Token NOTHING = new Token(Token.SYMBOL, "", Token.NONE);

	/** A list of tokens that is being read, on top of the one that is interrupted for it. */
	private static final class Feed {
		final Token[] tokens;
		final Macro macro;
		final Feed below;
		int at;

		Feed(Token[] tokens, Macro macro, Feed below) {
			this.tokens = tokens;
			this.macro = macro;
			this.below = below;
		}
	}

	private final Function<String, Unit> files;
	private final Macros macros;
	private final LiveOptions live;
	private final Warnings warnings;
	/** Not so for .properties files. */
	private final boolean isGlsl;
	/** The files that include each other right now. */
	private final Deque<String> open = new ArrayDeque<>();
	private final List<Token> out = new ArrayList<>(1 << 12);
	private final List<String> extensions = new ArrayList<>();
	private String version;
	/** What is being read. */
	private Feed top;
	private Unit unit;
	private int row;
	private int steps;
	/** How many calls of {@link #expand} lie inside each other. */
	private int depth;

	private Preprocessor(Function<String, Unit> files, Macros macros, LiveOptions live, Warnings warnings, boolean isGlsl) {
		this.files = files;
		this.macros = macros.copy();
		this.live = live;
		this.warnings = warnings;
		this.isGlsl = isGlsl;
	}

	/** @param files gives the file for a path and throws a PackException if there is none */
	static Result glsl(Unit unit, Function<String, Unit> files, Macros macros, LiveOptions live, Warnings warnings) {
		var run = new Preprocessor(files, macros, live, warnings, true);
		run.runFile(unit);
		return live.declared(new Result(run.version, run.extensions, run.out));
	}

	static Result glsl(Unit unit, Function<String, Unit> files, Macros macros, Warnings warnings) {
		return glsl(unit, files, macros, new LiveOptions(), warnings);
	}

	/**
	 * For a .properties file. Lines that are switched off or comments become empty ones: they end a value that a backslash continues, as in
	 * Iris.
	 */
	static String properties(Unit unit, Macros macros, Warnings warnings) {
		var run = new Preprocessor(null, macros, new LiveOptions(), warnings, false);
		run.unit = unit;
		var text = new StringBuilder();
		for (int i = 0; i < unit.parts.length;) {
			var part = unit.parts[i];
			run.row = part.row;
			i = run.runPart(part, i);
			for (var token : run.out) {
				if (token.gap() == Token.SPACE) {
					text.append(' ');
				}
				text.append(token.text());
			}
			run.out.clear();
			text.append('\n');
		}
		return text.toString();
	}

	private String place() {
		return unit.path + ":" + row;
	}

	/** Counts the work, so that a pack cannot keep it busy forever. */
	private void step() {
		if (++steps > MOST_STEPS || out.size() > MOST_TOKENS) {
			throw new PackException("The preprocessor finds no end in " + place());
		}
	}

	private void runFile(Unit file) {
		if (open.size() == DEEPEST) {
			throw new PackException("More than " + DEEPEST + " files include each other up to " + file.path);
		}
		steps += STEPS_PER_FILE;
		open.addLast(file.path);
		var outer = unit;
		unit = file;
		for (int i = 0; i < file.parts.length;) {
			var part = file.parts[i];
			row = part.row;
			step();
			i = runPart(part, i);
		}
		unit = outer;
		open.removeLast();
	}

	/** @return the part to go on with */
	private int runPart(Unit.Part part, int i) {
		switch (part.kind) {
			case TEXT -> {
				top = new Feed(part.tokens, null, null);
				expand(out, false);
			}
			case DEFINE -> {
				if (part.macro != null) {
					macros.put(part.macro);
				}
			}
			case UNDEF -> {
				if (part.tokens.length > 0) {
					macros.remove(part.tokens[0].text());
				}
			}
			case INCLUDE -> include(part.text);
			case IF, IFDEF, IFNDEF -> {
				return holds(part) ? i + 1 : nextBranch(part.next);
			}
			case ELIF, ELSE -> {
				// The branch before was taken
				int end = i;
				while (unit.parts[end].kind != Unit.Kind.ENDIF) {
					end = unit.parts[end].next;
				}
				return end + 1;
			}
			case VERSION -> {
				if (version == null) {
					version = part.text;
				}
			}
			case EXTENSION -> {
				if (!extensions.contains(part.text)) {
					extensions.add(part.text);
				}
			}
			case ERROR -> warnings.add("#error in " + place() + ": " + part.text);
			case ENDIF, IGNORED -> {
			}
		}
		return i + 1;
	}

	/**
	 * @param i the #elif, #else or #endif behind a branch that is not taken
	 * @return the part to go on with
	 */
	private int nextBranch(int i) {
		while (true) {
			var part = unit.parts[i];
			if (part.kind != Unit.Kind.ELIF || holds(part)) {
				return i + 1;
			}
			i = part.next;
		}
	}

	/** Whether the condition of an #if, #ifdef, #ifndef or #elif is true. */
	private boolean holds(Unit.Part part) {
		row = part.row;
		return switch (part.kind) {
			case IFDEF -> part.tokens.length > 0 && macros.has(part.tokens[0].text());
			case IFNDEF -> part.tokens.length > 0 && !macros.has(part.tokens[0].text());
			default -> {
				top = new Feed(part.tokens, null, null);
				var tokens = new ArrayList<Token>();
				expand(tokens, true);
				yield live.test(tokens, warnings, place());
			}
		};
	}

	private void include(String target) {
		String path = PackPath.resolve(PackPath.parent(unit.path), target);
		if (open.contains(path)) {
			throw new PackException("The files include each other in a circle: " + String.join(" -> ", open) + " -> " + path);
		}
		String place = place();
		Unit file;
		try {
			file = files.apply(path);
		} catch (PackException missing) {
			throw new PackException(missing.getMessage() + ", included in " + place, missing);
		}
		runFile(file);
	}

	/** The next token of what is being read, null at the end of the part. */
	private Token next() {
		while (top.at == top.tokens.length) {
			if (top.macro == null) {
				return null;
			}
			top = top.below;
		}
		step();
		return top.tokens[top.at++];
	}

	/** Whether the tokens come out of this macro. Like in C it stands for itself there. */
	private boolean isOpen(Macro macro) {
		for (var feed = top; feed != null; feed = feed.below) {
			if (feed.macro == macro) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Reads the top feed to its end.
	 *
	 * @param condition whether the word "defined" means something
	 */
	private void expand(List<Token> to, boolean condition) {
		if (++depth > DEEPEST) {
			throw new PackException("Macros nested too deeply in " + place());
		}
		var token = next();
		while (token != null) {
			var macro = token.isName() ? macros.get(token.text()) : null;
			if (condition && token.isName() && token.is("defined")) {
				defined(to);
			} else if (macro == null || isOpen(macro)) {
				to.add(token.isName() && token.text().startsWith("__") ? builtIn(token) : token);
			} else if (macro.parameters == null) {
				boolean isHaze = isGlsl && !condition && Haze.isDistance(macro) && Haze.isFactor(to);
				if (isHaze) {
					Haze.moveStart(to);
				}
				push(macro, isHaze ? Haze.scaled(macro.body[0]) : macro.body, token);
			} else {
				var after = next();
				if (after == null || !after.is("(")) {
					// Without parentheses it is just a name
					to.add(token);
					token = after;
					continue;
				}
				call(macro, token, to);
			}
			token = next();
		}
		depth--;
	}

	private Token builtIn(Token token) {
		return switch (token.text()) {
			case "__LINE__" -> new Token(Token.NUMBER, String.valueOf(row), token.gap());
			case "__FILE__" -> new Token(Token.NUMBER, "0", token.gap());
			case "__VERSION__" -> new Token(Token.NUMBER, version == null ? "110" : version.split(" ")[0], token.gap());
			default -> token;
		};
	}

	/** Reads what stands behind "defined", with parentheses or without. */
	private void defined(List<Token> to) {
		var name = next();
		boolean closed = name != null && name.is("(");
		if (closed) {
			name = next();
		}
		if (name == null || !name.isName() || closed && !(next() instanceof Token end && end.is(")"))) {
			warnings.add("\"defined\" without a name in " + place());
		}
		to.add(new Token(Token.NUMBER, name != null && macros.has(name.text()) ? "1" : "0", Token.SPACE));
	}

	/** Goes on with the tokens that a macro stands for. */
	private void push(Macro macro, Token[] tokens, Token instead) {
		if (tokens.length > 0) {
			if (tokens[0].gap() != instead.gap()) {
				if (tokens == macro.body) {
					tokens = tokens.clone();
				}
				tokens[0] = tokens[0].behind(instead.gap());
			}
			top = new Feed(tokens, macro, top);
		}
	}

	/** The opening parenthesis is already read. */
	private void call(Macro macro, Token name, List<Token> to) {
		var arguments = arguments(macro);
		if (arguments == null) {
			warnings.add("')' is missing after " + macro.name + " in " + place());
		} else if (arguments.size() != macro.parameters.length) {
			warnings.add(macro.name + " takes " + macro.parameters.length + " arguments, not " + arguments.size() + " as in " + place());
			to.add(name);
		} else {
			push(macro, fill(macro, arguments), name);
		}
	}

	/** Reads up to the closing parenthesis. Without one the result is null. */
	private List<List<Token>> arguments(Macro macro) {
		var arguments = new ArrayList<List<Token>>();
		var argument = new ArrayList<Token>();
		int nested = 0;
		while (true) {
			var token = next();
			if (token == null) {
				return null;
			}
			if (token.is(")") && nested-- == 0) {
				break;
			}
			if (token.is("(")) {
				nested++;
			}
			if (token.is(",") && nested == 0 && !(macro.variadic && arguments.size() == macro.parameters.length - 1)) {
				arguments.add(argument);
				argument = new ArrayList<>();
			} else if (token.kind() != Token.HINT) {
				argument.add(token);
			}
		}
		if (macro.parameters.length > 0 || !argument.isEmpty()) {
			arguments.add(argument);
		}
		if (macro.variadic && arguments.size() == macro.parameters.length - 1) {
			arguments.add(List.of());
		}
		return arguments;
	}

	/** The body with the arguments in it. They are expanded first, unless ## stands next to them. */
	private Token[] fill(Macro macro, List<List<Token>> arguments) {
		var filled = new ArrayList<Token>();
		var expanded = new Token[arguments.size()][];
		var body = macro.body;
		for (int i = 0; i < body.length; i++) {
			if (body[i].is("##") && !filled.isEmpty() && i + 1 < body.length) {
				var right = macro.slots[++i] < 0 ? List.of(body[i]) : arguments.get(macro.slots[i]);
				paste(filled, right);
				continue;
			}
			int slot = macro.slots[i];
			if (slot < 0) {
				filled.add(body[i]);
				continue;
			}
			boolean raw = i + 1 < body.length && body[i + 1].is("##");
			if (!raw && expanded[slot] == null) {
				expanded[slot] = expanded(arguments.get(slot));
			}
			int start = filled.size();
			filled.addAll(raw ? arguments.get(slot) : List.of(expanded[slot]));
			if (raw && filled.size() == start) {
				filled.add(NOTHING);
			}
			if (filled.size() > start) {
				filled.set(start, filled.get(start).behind(body[i].gap()));
			}
			steps += filled.size() - start;
			step();
		}
		filled.removeIf(token -> token.text().isEmpty());
		return filled.toArray(new Token[0]);
	}

	private Token[] expanded(List<Token> argument) {
		if (argument.stream().noneMatch(token -> token.isName() && macros.has(token.text()))) {
			return argument.toArray(new Token[0]);
		}
		var tokens = new ArrayList<Token>();
		var outer = top;
		top = new Feed(argument.toArray(new Token[0]), null, top);
		expand(tokens, false);
		top = outer;
		return tokens.toArray(new Token[0]);
	}

	/** Makes one token of the last on the left and the first on the right. */
	private static void paste(List<Token> left, List<Token> right) {
		if (right.isEmpty()) {
			return;
		}
		var before = left.removeLast();
		boolean first = true;
		for (var token : Lexer.tokens(before.text() + right.getFirst().text())) {
			left.add(first ? token.behind(before.gap()) : token);
			first = false;
		}
		left.addAll(right.subList(1, right.size()));
	}
}
