package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Something at the top level of a shader. "uniform float a, b;" are two of them, so that b can stay when a is not needed.
 *
 * <p>It reads as qualifiers, type, name, rest: <pre> VARIABLE flat out | vec4 | color | [2] = vec4[](...) FUNCTION | vec4 | mix3 | (vec4 a,
 * ...) {...} PROTOTYPE | vec4 | mix3 | (vec4 a, ...) BLOCK uniform | Name { float a; } | instance | [2] STRUCT | struct | Name | {...}
 * OTHER layout(triangles) in </pre> The name is null for a block without an instance and for everything under OTHER.
 */
record Item(Kind kind, List<Token> qualifiers, List<Token> type, String name, List<Token> rest) {
	enum Kind { VARIABLE, FUNCTION, PROTOTYPE, BLOCK, STRUCT, OTHER }

	private static final Set<String> QUALIFIERS = Set.of("const", "in", "out", "inout", "uniform", "buffer", "shared", "attribute",
			"varying", "centroid", "flat", "smooth", "noperspective", "patch", "sample", "invariant", "precise", "highp", "mediump", "lowp",
			"coherent", "volatile", "restrict", "readonly", "writeonly", "layout", "subroutine");
	private static final Set<String> STORAGES = Set.of("const", "in", "out", "uniform", "buffer", "shared", "attribute", "varying");

	/**
	 * A variable that the translation adds.
	 *
	 * @param rest its array, or its value behind a "="
	 */
	static Item variable(String qualifiers, String type, String name, String rest) {
		return new Item(Kind.VARIABLE, Lexer.list(qualifiers), Lexer.list(type), name,
				rest.startsWith("=") ? Lexer.spaced(rest) : Lexer.list(rest));
	}

	Item named(String name) {
		return name.equals(this.name) ? this : new Item(kind, qualifiers, type, name, rest);
	}

	/**
	 * The same with other qualifiers.
	 *
	 * @param last what comes behind them
	 */
	Item qualified(List<Token> qualifiers, String last) {
		var all = new ArrayList<>(qualifiers);
		all.addAll(all.isEmpty() ? Lexer.list(last) : Lexer.spaced(last));
		return new Item(kind, all, type, name, rest);
	}

	Item withoutQualifiers() {
		return new Item(kind, List.of(), type, name, rest);
	}

	List<Token> qualifiersWithout(Set<String> names) {
		return qualifiers.stream().filter(token -> !names.contains(token.text())).toList();
	}

	/** Also true for one that is only announced. */
	boolean isFunction() {
		return kind == Kind.FUNCTION || kind == Kind.PROTOTYPE;
	}

	/** Like "layout(depth_any) out float gl_FragDepth;". */
	boolean isBuiltIn() {
		return name != null && name.startsWith("gl_");
	}

	/** What a block without a name of its own declares, which can be used like any other variable. */
	List<String> members() {
		var members = new ArrayList<String>();
		for (int i = 2; i + 1 < type.size(); i++) {
			if (isMember(type, i)) {
				members.add(type.get(i).text());
			}
		}
		return members;
	}

	/** Whether the token is the name of something that a block or a struct declares. */
	static boolean isMember(List<Token> block, int at) {
		if (!block.get(at).isName() || at + 1 == block.size()) {
			return false;
		}
		var next = block.get(at + 1);
		return next.is(";") || next.is(",") || next.is("[");
	}

	/** Writes it down in a line of its own. */
	void print(StringBuilder out) {
		out.append('\n');
		Token.print(out, qualifiers, 0, qualifiers.size());
		Token.print(out, type, 0, type.size());
		if (name != null) {
			out.append(' ').append(name);
		}
		Token.print(out, rest, 0, rest.size());
		if (kind != Kind.FUNCTION) {
			out.append(';');
		}
	}

	/** Whether the pack hands something on with it that GLSL does not know itself. */
	boolean isOutput() {
		return kind == Kind.VARIABLE && storage().equals("out") && !isBuiltIn();
	}

	/** "in", "uniform" and so on, or an empty text. "varying in" is "in". */
	String storage() {
		String storage = "";
		for (var token : qualifiers) {
			if (STORAGES.contains(token.text()) && !token.is("varying") || token.is("varying") && storage.isEmpty()) {
				storage = token.text();
			}
		}
		return storage;
	}

	boolean has(String qualifier) {
		for (var token : qualifiers) {
			if (token.is(qualifier)) {
				return true;
			}
		}
		return false;
	}

	/** The type of a variable without its array. */
	String typeName() {
		return type.getFirst().text();
	}

	/** What stands in brackets behind the type and the name, e.g. "[2][3]". */
	List<Token> array() {
		var array = new ArrayList<Token>();
		for (var part : List.of(rest, type.subList(1, type.size()))) {
			for (int i = 0; i < part.size() && part.get(i).is("[");) {
				int end = close(part, i) + 1;
				array.addAll(part.subList(i, end));
				i = end;
			}
		}
		return array;
	}

	/** 1 without an array, 0 if the size is not just a number. */
	int arraySize() {
		var array = array();
		if (array.isEmpty()) {
			return 1;
		}
		return array.size() == 3 && array.get(1).kind() == Token.NUMBER ? OutputLocations.index(array.get(1)) : 0;
	}

	/** Everything like "layout(rgba16f, binding = 2)" in front of it, or an empty text. */
	String layout() {
		var layout = new StringBuilder();
		for (int i = 0; i < qualifiers.size(); i++) {
			if (qualifiers.get(i).is("layout")) {
				int end = close(qualifiers, i);
				Token.print(layout, qualifiers, i, Math.min(end + 1, qualifiers.size()));
				i = end;
			}
		}
		return layout.toString().trim();
	}

	/** @param place what the tokens belong to, for the message if they cannot be understood */
	static List<Item> parse(List<Token> tokens, String place) {
		var reader = new Reader(clean(tokens), place);
		while (reader.at < reader.tokens.size()) {
			reader.item();
		}
		return reader.items;
	}

	/** Without hints, and "unsigned int" as one word. */
	private static List<Token> clean(List<Token> tokens) {
		var clean = new ArrayList<Token>(tokens.size());
		for (int i = 0; i < tokens.size(); i++) {
			var token = tokens.get(i);
			if (token.is("unsigned") && i + 1 < tokens.size() && tokens.get(i + 1).is("int")) {
				clean.add(new Token(Token.NAME, "uint", token.gap()));
				i++;
			} else if (token.kind() != Token.HINT) {
				clean.add(token);
			}
		}
		return clean;
	}

	/** Where the bracket ends that opens at the index, the end of the list if it does not. */
	static int close(List<Token> tokens, int open) {
		int depth = 0;
		for (int i = open; i < tokens.size(); i++) {
			if (tokens.get(i).kind() != Token.SYMBOL) {
				continue;
			}
			switch (tokens.get(i).text()) {
				case "(", "[", "{" -> depth++;
				case ")", "]", "}" -> {
					if (--depth == 0) {
						return i;
					}
				}
				default -> {
				}
			}
		}
		return tokens.size();
	}

	/** Goes through the tokens from left to right. Every method leaves {@link #at} behind what it has read. */
	private static final class Reader {
		final List<Token> tokens;
		final String place;
		final List<Item> items = new ArrayList<>();
		int at;

		Reader(List<Token> tokens, String place) {
			this.tokens = tokens;
			this.place = place;
		}

		boolean is(String text) {
			return at < tokens.size() && tokens.get(at).is(text);
		}

		PackException broken() {
			int start = Math.max(0, Math.min(at, tokens.size()) - 12);
			return new PackException("Cannot understand " + place + " at the end of: "
					+ Token.print(tokens.subList(start, Math.min(at + 1, tokens.size()))).trim().replace('\n', ' '));
		}

		/** Behind the bracket that opens here. */
		void skip() {
			at = close(tokens, at) + 1;
			if (at > tokens.size()) {
				throw broken();
			}
		}

		void arrays() {
			while (is("[")) {
				skip();
			}
		}

		String word() {
			if (at >= tokens.size() || !tokens.get(at).isName()) {
				throw broken();
			}
			return tokens.get(at++).text();
		}

		void item() {
			if (is(";")) {
				at++;
				return;
			}
			if (is("precision")) {
				skipToSemicolon();
				if (at == tokens.size()) {
					throw broken();
				}
				return;
			}
			int start = at;
			skipQualifiers();
			var qualifiers = tokens.subList(start, at);
			if (is(";") || !qualifiers.isEmpty() && isNameList()) {
				int rest = at;
				skipToSemicolon();
				items.add(new Item(Kind.OTHER, qualifiers, List.of(), null, tokens.subList(rest, at)));
				return;
			}
			int type = at;
			String name = word();
			if (name.equals("struct")) {
				type = struct(type);
				if (is(";")) {
					return;
				}
			} else if (is("{")) {
				block(qualifiers, type);
				return;
			}
			arrays();
			variables(qualifiers, tokens.subList(type, at));
		}

		private void skipToSemicolon() {
			while (at < tokens.size() && !is(";")) {
				at++;
			}
		}

		private void skipQualifiers() {
			while (at < tokens.size() && QUALIFIERS.contains(tokens.get(at).text())) {
				boolean layout = is("layout");
				at++;
				if (is("(")) {
					skip();
				} else if (layout) {
					throw broken();
				}
			}
		}

		/** Like in "invariant gl_Position;", where no type stands in front of the name. */
		private boolean isNameList() {
			return at + 1 < tokens.size() && (tokens.get(at + 1).is(",") || tokens.get(at + 1).is(";"));
		}

		/** @return where the type begins that variables behind the struct have */
		int struct(int start) {
			if (is("{")) {
				skip();
				return start;
			}
			int name = at;
			word();
			if (!is("{")) {
				throw broken();
			}
			int open = at;
			skip();
			items.add(new Item(Kind.STRUCT, List.of(), tokens.subList(start, name), tokens.get(name).text(), tokens.subList(open, at)));
			if (!is(";")) {
				variables(tokens.subList(start, start), tokens.subList(name, name + 1));
			}
			return at;
		}

		void block(List<Token> qualifiers, int start) {
			skip();
			var type = tokens.subList(start, at);
			String name = is(";") ? null : word();
			int rest = at;
			arrays();
			if (!is(";")) {
				throw broken();
			}
			items.add(new Item(Kind.BLOCK, qualifiers, sizesBehindNames(type), name, tokens.subList(rest, at)));
		}

		/** Some drivers do not find the open end of a buffer in "uint[] data;", but in "uint data[];". */
		private static List<Token> sizesBehindNames(List<Token> block) {
			for (int i = 0; i + 3 < block.size(); i++) {
				if (block.get(i).is("[") && block.get(i + 1).is("]") && block.get(i + 2).isName() && block.get(i + 3).is(";")) {
					block = new ArrayList<>(block);
					Collections.rotate(block.subList(i, i + 3), 1);
				}
			}
			return block;
		}

		void variables(List<Token> qualifiers, List<Token> type) {
			do {
				String name = word();
				int rest = at;
				if (is("(")) {
					function(qualifiers, type, name);
					return;
				}
				while (at < tokens.size() && !is(",") && !is(";")) {
					if (is("(") || is("[") || is("{")) {
						skip();
					} else {
						at++;
					}
				}
				items.add(new Item(Kind.VARIABLE, qualifiers, type, name, tokens.subList(rest, at)));
			} while (is(",") && at++ >= 0);
			if (!is(";")) {
				throw broken();
			}
		}

		void function(List<Token> qualifiers, List<Token> type, String name) {
			int start = at;
			skip();
			boolean body = is("{");
			if (body) {
				skip();
			}
			items.add(new Item(body ? Kind.FUNCTION : Kind.PROTOTYPE, qualifiers, type, name, tokens.subList(start, at)));
		}
	}
}
