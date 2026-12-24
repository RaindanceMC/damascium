package de.raindancer118.damascium.shaders;

import java.util.List;

/**
 * The expression after #if, with its macros already replaced. What cannot be read counts as 0 and leaves a warning: that is how Iris treats
 * it, and there are packs that rely on it.
 */
final class Condition {
	private static final int DEEPEST = 200;

	private final List<Token> tokens;
	private int at;
	private int depth;
	private String problem;

	private Condition(List<Token> tokens) {
		this.tokens = tokens;
	}

	static boolean test(List<Token> tokens, Warnings warnings, String place) {
		return value(tokens, warnings, place) != 0;
	}

	/** What it calculates, like C does with numbers of 64 bits. */
	static long value(List<Token> tokens, Warnings warnings, String place) {
		var condition = new Condition(tokens);
		long value = condition.choice();
		if (condition.at < tokens.size()) {
			condition.complain("unexpected '" + tokens.get(condition.at).text() + "'");
		}
		if (condition.problem != null) {
			warnings.add("Condition \"" + Token.print(tokens).trim() + "\" in " + place + ": " + condition.problem);
		}
		return value;
	}

	private void complain(String what) {
		if (problem == null) {
			problem = what;
		}
	}

	/** The next token, or an empty text at the end. */
	private String peek() {
		return at < tokens.size() ? tokens.get(at).text() : "";
	}

	private boolean take(String symbol) {
		if (!peek().equals(symbol)) {
			return false;
		}
		at++;
		return true;
	}

	/** Everything, down to "a ? b : c". */
	private long choice() {
		long condition = binary(1);
		if (!take("?")) {
			return condition;
		}
		deeper();
		long yes = choice();
		if (!take(":")) {
			complain("missing ':'");
		}
		long no = choice();
		depth--;
		return condition != 0 ? yes : no;
	}

	private void deeper() {
		if (++depth > DEEPEST) {
			throw new PackException("Condition with more than " + DEEPEST + " levels");
		}
	}

	/** The higher, the closer it binds. 0 for what is no operator. */
	private static int rank(String operator) {
		return switch (operator) {
			case "||" -> 1;
			case "&&" -> 2;
			case "|" -> 3;
			case "^" -> 4;
			case "&" -> 5;
			case "==", "!=" -> 6;
			case "<", ">", "<=", ">=" -> 7;
			case "<<", ">>" -> 8;
			case "+", "-" -> 9;
			case "*", "/", "%" -> 10;
			default -> 0;
		};
	}

	/** @param lowest the rank of operators from which on they belong to this part */
	private long binary(int lowest) {
		long left = unary();
		while (true) {
			String operator = peek();
			int rank = rank(operator);
			if (rank < lowest || rank == 0) {
				return left;
			}
			at++;
			left = apply(operator, left, binary(rank + 1));
		}
	}

	private long apply(String operator, long a, long b) {
		return switch (operator) {
			case "||" -> a != 0 || b != 0 ? 1 : 0;
			case "&&" -> a != 0 && b != 0 ? 1 : 0;
			case "|" -> a | b;
			case "^" -> a ^ b;
			case "&" -> a & b;
			case "==" -> a == b ? 1 : 0;
			case "!=" -> a != b ? 1 : 0;
			case "<" -> a < b ? 1 : 0;
			case ">" -> a > b ? 1 : 0;
			case "<=" -> a <= b ? 1 : 0;
			case ">=" -> a >= b ? 1 : 0;
			case "<<" -> a << b;
			case ">>" -> a >> b;
			case "+" -> a + b;
			case "-" -> a - b;
			case "*" -> a * b;
			default -> {
				if (b == 0) {
					complain("division by zero");
					yield 0;
				}
				yield operator.equals("/") ? a / b : a % b;
			}
		};
	}

	/** Not recursive for signs, so a line of a million of them is harmless. */
	private long unary() {
		int start = at;
		while (peek().equals("!") || peek().equals("~") || peek().equals("-") || peek().equals("+")) {
			at++;
		}
		int end = at;
		long value = primary();
		for (int i = end - 1; i >= start; i--) {
			value = switch (tokens.get(i).text()) {
				case "!" -> value == 0 ? 1 : 0;
				case "~" -> ~value;
				case "-" -> -value;
				default -> value;
			};
		}
		return value;
	}

	private long primary() {
		if (at >= tokens.size()) {
			complain("ends too early");
			return 0;
		}
		var token = tokens.get(at);
		if (token.kind() == Token.NUMBER) {
			at++;
			return number(token.text());
		}
		if (token.isName()) {
			at++;
			return 0;
		}
		if (!token.is("(")) {
			complain("unexpected '" + token.text() + "'");
			return 0;
		}
		deeper();
		at++;
		long value = choice();
		if (!take(")")) {
			complain("missing ')'");
		}
		depth--;
		return value;
	}

	private long number(String text) {
		try {
			boolean hex = text.startsWith("0x") || text.startsWith("0X");
			if (!hex && (text.indexOf('.') >= 0 || text.indexOf('e') >= 0 || text.indexOf('E') >= 0)) {
				return (long) Double.parseDouble(text);
			}
			String suffixes = hex ? "uUlL" : "uUlLfF";
			int end = text.length();
			while (end > 1 && suffixes.indexOf(text.charAt(end - 1)) >= 0) {
				end--;
			}
			String digits = text.substring(hex ? 2 : 0, end);
			if (hex) {
				return Long.parseUnsignedLong(digits, 16);
			}
			return digits.length() > 1 && digits.charAt(0) == '0' ? Long.parseLong(digits, 8) : Long.parseUnsignedLong(digits);
		} catch (NumberFormatException broken) {
			complain("bad number " + text);
			return 0;
		}
	}
}
