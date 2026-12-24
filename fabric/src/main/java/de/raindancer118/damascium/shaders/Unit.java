package de.raindancer118.damascium.shaders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A file as tokens, cut at its preprocessor lines. Built once, then every program that includes the file runs through it. */
final class Unit {
	enum Kind { TEXT, DEFINE, UNDEF, INCLUDE, IF, IFDEF, IFNDEF, ELIF, ELSE, ENDIF, VERSION, EXTENSION, ERROR, IGNORED }

	/** Lines of text up to the next directive, or one directive. */
	static final class Part {
		final Kind kind;
		/** Where it begins, counted from 1. */
		final int row;
		/** The text, or what stands behind the name of the directive. */
		final Token[] tokens;
		/** The path of an #include, the words after #version and #extension. */
		String text;
		/** What a #define makes, null if it is broken. */
		Macro macro;
		/** For #if, #elif and #else the part to look at if this branch is not taken. */
		int next;

		Part(Kind kind, int row, Token[] tokens) {
			this.kind = kind;
			this.row = row;
			this.tokens = tokens;
		}
	}

	private static final int DEEPEST = 256;
	private static final String INCLUDE = "include";
	/** The parameter that a "..." makes. */
	static final String OTHER_ARGUMENTS = "__VA_ARGS__";

	final String path;
	final Part[] parts;
	private final Warnings warnings;

	private Unit(String path, List<Part> parts, Warnings warnings) {
		this.path = path;
		this.warnings = warnings;
		linkBranches(parts);
		this.parts = parts.toArray(new Part[0]);
	}

	static Unit glsl(SourceFile file, Warnings warnings) {
		var parts = new ArrayList<Part>();
		var lexer = new Lexer(file.lines(), false);
		var text = new ArrayList<Token>();
		int start = 1;
		while (lexer.hasNext()) {
			int row = lexer.row();
			var line = lexer.next();
			if (line.isEmpty()) {
				continue;
			}
			if (!line.getFirst().is("#")) {
				if (text.isEmpty()) {
					start = row + 1;
				}
				text.addAll(line);
				continue;
			}
			if (!text.isEmpty()) {
				parts.add(new Part(Kind.TEXT, start, text.toArray(new Token[0])));
				text.clear();
			}
			parts.add(directive(file, line, row, warnings));
		}
		if (!text.isEmpty()) {
			parts.add(new Part(Kind.TEXT, start, text.toArray(new Token[0])));
		}
		return new Unit(file.path(), parts, warnings);
	}

	/** Every line is a part of its own here, and one that starts with # but is no directive is a comment. */
	static Unit properties(SourceFile file, Warnings warnings) {
		var parts = new ArrayList<Part>();
		var lexer = new Lexer(file.lines(), true);
		while (lexer.hasNext()) {
			int row = lexer.row();
			var line = lexer.next();
			if (line.isEmpty()) {
				continue;
			}
			if (!line.getFirst().is("#") && !line.getFirst().is("##")) {
				line.removeIf(token -> token.is("#") || token.is("##"));
				parts.add(new Part(Kind.TEXT, row + 1, line.toArray(new Token[0])));
			} else if (isPropertiesDirective(line)) {
				parts.add(directive(file, line, row, warnings));
			} else {
				parts.add(new Part(Kind.TEXT, row + 1, new Token[0]));
			}
		}
		return new Unit(file.path(), parts, warnings);
	}

	private static boolean isPropertiesDirective(List<Token> line) {
		if (line.size() < 2 || !line.getFirst().is("#") || line.get(1).gap() != Token.NONE) {
			return false;
		}
		var kind = kind(line.get(1).text());
		return kind != null && kind != Kind.INCLUDE && kind != Kind.VERSION && kind != Kind.EXTENSION;
	}

	/** Null for a directive that nobody knows. */
	private static Kind kind(String name) {
		return switch (name) {
			case "define" -> Kind.DEFINE;
			case "undef" -> Kind.UNDEF;
			case INCLUDE -> Kind.INCLUDE;
			case "if" -> Kind.IF;
			case "ifdef" -> Kind.IFDEF;
			case "ifndef" -> Kind.IFNDEF;
			case "elif" -> Kind.ELIF;
			case "else" -> Kind.ELSE;
			case "endif" -> Kind.ENDIF;
			case "version" -> Kind.VERSION;
			case "extension" -> Kind.EXTENSION;
			case "error" -> Kind.ERROR;
			case "pragma", "line", "warning" -> Kind.IGNORED;
			default -> null;
		};
	}

	private static Part directive(SourceFile file, List<Token> line, int row, Warnings warnings) {
		String place = file.path() + ":" + (row + 1);
		var kind = line.size() > 1 ? kind(line.get(1).text()) : Kind.IGNORED;
		if (kind == null) {
			warnings.add("Unknown directive #" + line.get(1).text() + " in " + place);
			kind = Kind.IGNORED;
		}
		var rest = line.subList(Math.min(2, line.size()), line.size());
		rest.removeIf(token -> token.kind() == Token.HINT);
		var part = new Part(kind, row + 1, rest.toArray(new Token[0]));
		switch (kind) {
			case VERSION, EXTENSION, ERROR -> part.text = Token.print(rest).trim();
			case INCLUDE -> part.text = target(file.lines()[row]);
			case IFDEF, IFNDEF, UNDEF -> {
				if (rest.isEmpty()) {
					warnings.add("A name is missing in " + place);
				}
			}
			case DEFINE -> {
				part.macro = macro(rest);
				if (part.macro == null) {
					warnings.add("Broken #define in " + place);
				}
			}
			default -> {
			}
		}
		return part;
	}

	/** The path behind an #include. Paths may hold anything, so they are taken from the line instead of its tokens. */
	static String target(String line) {
		String rest = line.substring(line.indexOf(INCLUDE) + INCLUDE.length()).trim();
		if (rest.startsWith("\"")) {
			int end = rest.indexOf('"', 1);
			return end < 0 ? rest.substring(1) : rest.substring(1, end);
		}
		int comment = rest.indexOf(" /");
		return comment < 0 ? rest : rest.substring(0, comment).trim();
	}

	/** @param line what stands behind the #define */
	private static Macro macro(List<Token> line) {
		if (line.isEmpty() || !line.getFirst().isName()) {
			return null;
		}
		String name = line.getFirst().text();
		int body = 1;
		String[] parameters = null;
		if (line.size() > 1 && line.get(1).is("(") && line.get(1).gap() == Token.NONE) {
			var names = new ArrayList<String>();
			body = 2;
			while (body < line.size() && !line.get(body).is(")")) {
				var token = line.get(body++);
				if (token.isName()) {
					names.add(token.text());
				} else if (token.is(".") && !names.contains(OTHER_ARGUMENTS)) {
					names.add(OTHER_ARGUMENTS);
				}
			}
			if (body++ >= line.size()) {
				return null;
			}
			parameters = names.toArray(new String[0]);
		}
		var tokens = line.subList(body, line.size()).toArray(new Token[0]);
		if (tokens.length > 0) {
			tokens[0] = tokens[0].behind(Token.NONE);
		}
		return new Macro(name, parameters, tokens);
	}

	/** Connects the branches of every condition. */
	private void linkBranches(List<Part> parts) {
		var open = new ArrayDeque<Integer>();
		for (int i = 0; i < parts.size(); i++) {
			var part = parts.get(i);
			switch (part.kind) {
				case IF, IFDEF, IFNDEF -> {
					if (open.size() == DEEPEST) {
						throw new PackException("More than " + DEEPEST + " conditions inside each other in " + path + ":" + part.row);
					}
					open.push(i);
				}
				case ELIF, ELSE, ENDIF -> {
					if (open.isEmpty()) {
						warnings.add("#" + part.kind.name().toLowerCase(Locale.ROOT) + " without #if in " + path + ":" + part.row);
						parts.set(i, new Part(Kind.IGNORED, part.row, part.tokens));
						continue;
					}
					parts.get(open.pop()).next = i;
					if (part.kind != Kind.ENDIF) {
						open.push(i);
					}
				}
				default -> {
				}
			}
		}
		if (!open.isEmpty()) {
			warnings.add("#endif is missing in " + path + " for the condition in line " + parts.get(open.peek()).row);
			while (!open.isEmpty()) {
				parts.get(open.pop()).next = parts.size();
				parts.add(new Part(Kind.ENDIF, 0, new Token[0]));
			}
		}
	}
}
