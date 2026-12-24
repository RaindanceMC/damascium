package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Splits text into tokens. Comments disappear, except for the lines in them that talk to the loader. */
final class Lexer {
	/** Every ASCII character as a text, so that symbols need no new ones. */
	private static final String[] SYMBOLS = new String[128];
	/** Symbols of several characters, the longer ones first. */
	private static final String[] PAIRS = {"<<=", ">>=", "##", "&&", "||", "^^", "==", "!=", "<=", ">=", "<<", ">>", "++", "--", "+=", "-=",
		"*=", "/=", "%=", "&=", "|=", "^="};
	private static final String[] DIRECTIVES = {"DRAWBUFFERS:", "RENDERTARGETS:"};

	static {
		for (int i = 0; i < SYMBOLS.length; i++) {
			SYMBOLS[i] = String.valueOf((char) i);
		}
	}

	private final String[] lines;
	private final boolean properties;
	/** A name appears hundreds of times, one String is enough. */
	private final Map<String, String> names = new HashMap<>();
	private int row;
	private boolean inComment;
	private int gap = Token.LINE;
	private List<Token> out;

	/** @param properties for .properties files: slashes begin no comment, and a backslash at the end of a line stays there */
	Lexer(String[] lines, boolean properties) {
		this.lines = lines;
		this.properties = properties;
	}

	/** All tokens of a text at once, the first one without a gap. */
	static Token[] tokens(String text) {
		if (text.isEmpty()) {
			return new Token[0];
		}
		var lexer = new Lexer(SourceFile.splitLines(text), false);
		lexer.out = new ArrayList<>();
		while (lexer.row < lexer.lines.length) {
			lexer.readLine(lexer.lines[lexer.row++]);
		}
		var tokens = lexer.out.toArray(new Token[0]);
		if (tokens.length > 0) {
			tokens[0] = tokens[0].behind(Token.NONE);
		}
		return tokens;
	}

	/** The same as a list that cannot be changed. */
	static List<Token> list(String text) {
		return List.of(tokens(text));
	}

	/** With a space in front, for text that is put behind something else. */
	static List<Token> spaced(String text) {
		var tokens = tokens(text);
		tokens[0] = tokens[0].behind(Token.SPACE);
		return List.of(tokens);
	}

	boolean hasNext() {
		return row < lines.length;
	}

	/** Counted from 1, for messages. */
	int row() {
		return row;
	}

	/** The tokens of the next line, together with the lines that a backslash at the end adds to it. */
	List<Token> next() {
		out = new ArrayList<>();
		String line = lines[row++];
		if (!properties && line.endsWith("\\")) {
			line = continued(line);
		}
		readLine(line);
		return out;
	}

	private String continued(String line) {
		var whole = new StringBuilder(line);
		while (line.endsWith("\\") && row < lines.length) {
			whole.setLength(whole.length() - 1);
			line = lines[row++];
			whole.append(line);
		}
		return whole.toString();
	}

	static boolean isDigit(char c) {
		return c >= '0' && c <= '9';
	}

	static boolean isNameStart(char c) {
		return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
	}

	static boolean isNamePart(char c) {
		return isNameStart(c) || isDigit(c);
	}

	private void readLine(String line) {
		gap = Token.LINE;
		int n = line.length();
		int i = 0;
		while (i < n) {
			if (inComment) {
				i = skipComment(line, i, i);
				continue;
			}
			char c = line.charAt(i);
			if (c <= ' ') {
				gap = Math.max(gap, Token.SPACE);
				i++;
			} else if (isNameStart(c)) {
				int end = i + 1;
				while (end < n && isNamePart(line.charAt(end))) {
					end++;
				}
				String name = line.substring(i, end);
				String known = names.putIfAbsent(name, name);
				add(Token.NAME, known == null ? name : known);
				i = end;
			} else if (isDigit(c) || c == '.' && i + 1 < n && isDigit(line.charAt(i + 1))) {
				int end = numberEnd(line, i);
				add(Token.NUMBER, line.substring(i, end));
				i = end;
			} else if (c == '/' && !properties && line.startsWith("//", i)) {
				findDrawBuffers(line, i + 2, n);
				break;
			} else if (c == '/' && !properties && line.startsWith("/*", i)) {
				inComment = true;
				gap = Math.max(gap, Token.SPACE);
				i = skipComment(line, i, i + 2);
			} else {
				String symbol = symbol(line, i, c);
				add(Token.SYMBOL, symbol);
				i += symbol.length();
			}
		}
	}

	private void add(int kind, String text) {
		out.add(new Token(kind, text, gap));
		gap = Token.NONE;
	}

	private static String symbol(String line, int i, char c) {
		char next = i + 1 < line.length() ? line.charAt(i + 1) : ' ';
		if (next == '=' || next == c) {
			for (String pair : PAIRS) {
				if (line.startsWith(pair, i)) {
					return pair;
				}
			}
		}
		return c < SYMBOLS.length ? SYMBOLS[c] : String.valueOf(c);
	}

	/** Letters, dots and the sign of an exponent belong to it, like in C. */
	private static int numberEnd(String line, int i) {
		int n = line.length();
		boolean hex = line.startsWith("0x", i) || line.startsWith("0X", i);
		while (i < n && (isNamePart(line.charAt(i)) || line.charAt(i) == '.')) {
			char c = line.charAt(i++);
			if (!hex && (c == 'e' || c == 'E') && i < n && (line.charAt(i) == '+' || line.charAt(i) == '-')) {
				i++;
			}
		}
		return i;
	}

	/**
	 * @param start where the comment begins on this line
	 * @return where the line goes on
	 */
	private int skipComment(String line, int start, int from) {
		int close = line.indexOf("*/", from);
		int end = close < 0 ? line.length() : close + 2;
		if (start == 0 || start == from) {
			findConstant(line.substring(start, close < 0 ? end : close).trim());
		}
		findDrawBuffers(line, start, end);
		inComment = close < 0;
		return end;
	}

	/** Packs hide formats like "const int colortex0Format = RGB16F;" in comments because GLSL does not know RGB16F. */
	private void findConstant(String line) {
		if (line.startsWith("const") && line.indexOf('=') > 0 && line.indexOf(';') > 0) {
			addHint(line.substring(0, line.indexOf(';') + 1));
		}
	}

	/** The value stays empty behind a "!" if it does not stand alone in its comment, the way Iris wants it. */
	private void findDrawBuffers(String line, int from, int to) {
		for (String directive : DIRECTIVES) {
			for (int i = line.indexOf(directive, from); i >= 0 && i < to; i = line.indexOf(directive, i + 1)) {
				int close = line.indexOf("*/", i);
				boolean valid = close >= 0 && line.substring(0, i).trim().endsWith("/*");
				addHint(valid ? directive + line.substring(i + directive.length(), close).trim() : directive + "!");
			}
		}
	}

	private void addHint(String text) {
		out.add(new Token(Token.HINT, text, Token.LINE));
	}
}
