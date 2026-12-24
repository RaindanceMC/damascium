package de.raindancer118.damascium.shaders;

import java.util.List;

/** A piece of GLSL. Every program that includes a file shares its tokens, so they never change. */
record Token(int kind, String text, int gap) {
	static final int NAME = 0;
	static final int NUMBER = 1;
	static final int SYMBOL = 2;
	/** A line inside a comment that is meant for the loader, e.g. "DRAWBUFFERS:02" or "const int colortex0Format = RGB16F;". */
	static final int HINT = 3;

	/** What stands before the token: nothing, a space or a line break. */
	static final int NONE = 0;
	static final int SPACE = 1;
	static final int LINE = 2;

	boolean is(String other) {
		return text.equals(other);
	}

	boolean isName() {
		return kind == NAME;
	}

	/** The same at this place under another name. */
	Token named(String name) {
		return is(name) ? this : new Token(kind, name, gap);
	}

	Token behind(int gap) {
		return gap == this.gap ? this : new Token(kind, text, gap);
	}

	static String print(List<Token> tokens) {
		var out = new StringBuilder(tokens.size() * 6);
		print(out, tokens, 0, tokens.size());
		return out.toString();
	}

	static void print(StringBuilder out, List<Token> tokens, int from, int to) {
		boolean name = false;
		for (int i = from; i < to; i++) {
			var token = tokens.get(i);
			if (token.kind == HINT) {
				continue;
			}
			if (token.gap == LINE) {
				out.append('\n');
			} else if (token.gap == SPACE
					|| !out.isEmpty() && !(name && token.is(".")) && sticks(out.charAt(out.length() - 1), token.text.charAt(0))) {
				out.append(' ');
			}
			out.append(token.text);
			name = token.isName();
		}
	}

	/** Two tokens that came together through a macro must not read as one, like "-" and "-1". */
	private static boolean sticks(char before, char after) {
		if (Lexer.isNamePart(before)) {
			return Lexer.isNamePart(after) || after == '.';
		}
		if (before == '.') {
			return Lexer.isDigit(after);
		}
		return "+-*/%<>=!&|^".indexOf(before) >= 0 && "+-*/<>=&|^".indexOf(after) >= 0;
	}
}
