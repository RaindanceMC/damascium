package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The formulas behind the uniforms that a pack defines itself.
 *
 * <p>Everything is a vector of floats, a boolean is 0 or 1. Which functions there are and that "and" binds as strong as "or" comes from
 * Iris (IrisFunctions, IrisOptions, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Expression {
	/** The result is only valid until the next call. */
	interface Node {
		float[] get();
	}

	/** A plain number. In front of smooth it is only a name for what gets smoothed. */
	record Literal(float[] value) implements Node {
		@Override
		public float[] get() {
			return value;
		}
	}

	/** Packs come from anywhere, none of them may fill the stack. */
	private static final int DEEPEST = 200;
	/** What may stand behind a point: four characters for each part of a vector, the ones of the first part come first. */
	private static final String PARTS = "xrs0ygt1zbp2waq3";
	private static final int MOST_OPERATIONS = 2000;
	/** The operators, those that bind the strongest come last. */
	private static final String[][] LEVELS = {{"&&", "||"}, {"==", "!=", "\u2260", "<=", "\u2264", ">=", "\u2265", "<", ">"}, {"+", "-"},
		{"*", "/", "%"}};
	private final String text;
	private final Function<String, Node> names;
	private final Supplier<Float> seconds;
	private int at;
	private int depth;
	private int operations;

	private Expression(String text, Function<String, Node> names, Supplier<Float> seconds) {
		this.text = text;
		this.names = names;
		this.seconds = seconds;
	}

	/**
	 * @param names what a word means, null for words that nobody knows
	 * @param seconds how long the last picture took, for the smooth function
	 */
	static Node read(String text, Function<String, Node> names, Supplier<Float> seconds) {
		var reader = new Expression(text, names, seconds);
		var node = reader.level(0);
		reader.space();
		if (reader.at < text.length()) {
			throw reader.broken("unexpected " + text.charAt(reader.at));
		}
		return node;
	}

	private PackException broken(String why) {
		return new PackException("Cannot read \"" + text + "\": " + why);
	}

	private void space() {
		while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
			at++;
		}
	}

	private boolean take(String word) {
		space();
		if (text.startsWith(word, at)) {
			at += word.length();
			return true;
		}
		return false;
	}

	private void expect(String word) {
		if (!take(word)) {
			throw broken("no " + word);
		}
	}

	/** @param level of {@link #LEVELS}, everything from there on belongs together */
	private Node level(int level) {
		if (level == LEVELS.length) {
			return single();
		}
		var left = level(level + 1);
		while (true) {
			String operator = operator(level);
			if (operator == null) {
				return left;
			}
			if (++operations > MOST_OPERATIONS) {
				throw broken("too long");
			}
			left = ExpressionFunctions.operation(operator, left, level(level + 1));
		}
	}

	/** @return the operator of the level that comes next, null if there is none */
	private String operator(int level) {
		for (String operator : LEVELS[level]) {
			if (take(operator)) {
				return operator;
			}
		}
		return null;
	}

	/** Something without an operator behind it. */
	private Node single() {
		if (++depth > DEEPEST) {
			throw broken("too deep");
		}
		var node = part();
		depth--;
		return node;
	}

	private Node part() {
		if (take("!")) {
			var node = single();
			return ExpressionFunctions.number(() -> node.get()[0] == 0 ? 1 : 0);
		}
		if (take("-")) {
			return ExpressionFunctions.each(single(), new Literal(new float[] {-1}), (a, b) -> a * b);
		}
		if (take("+")) {
			return single();
		}
		Node node;
		if (take("(")) {
			node = level(0);
			expect(")");
		} else {
			space();
			if (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '.')) {
				return literal();
			}
			node = word();
		}
		while (take(".")) {
			int part = PARTS.indexOf(at < text.length() ? text.charAt(at++) : ' ');
			if (part < 0) {
				throw broken("no part of a vector behind the point");
			}
			node = part(node, part / 4);
		}
		return node;
	}

	/** A number of a vector, or a column of a matrix. */
	private Node part(Node vector, int part) {
		var column = new float[4];
		var single = new float[1];
		return () -> {
			float[] all = vector.get();
			if (all.length < 16) {
				single[0] = part < all.length ? all[part] : 0;
				return single;
			}
			System.arraycopy(all, part * 4, column, 0, 4);
			return column;
		};
	}

	private Node literal() {
		int start = at;
		while (at < text.length() && (Character.isLetterOrDigit(text.charAt(at)) || text.charAt(at) == '.'
				|| (text.charAt(at) == '-' || text.charAt(at) == '+') && Character.toLowerCase(text.charAt(at - 1)) == 'e')) {
			at++;
		}
		try {
			float value = Float.parseFloat(text.substring(start, at));
			return new Literal(new float[] {value});
		} catch (NumberFormatException broken) {
			throw broken("no number: " + text.substring(start, at));
		}
	}

	private Node word() {
		int start = at;
		while (at < text.length() && (Character.isLetterOrDigit(text.charAt(at)) || text.charAt(at) == '_')) {
			at++;
		}
		String name = text.substring(start, at);
		if (name.isEmpty()) {
			throw broken("something is missing at " + at);
		}
		if (take("(")) {
			var arguments = arguments();
			var call = ExpressionFunctions.call(name, arguments, seconds);
			if (call == null) {
				throw broken("no function " + name + " with " + arguments.size() + " arguments");
			}
			return call;
		}
		var node = switch (name) {
			case "true" -> ExpressionFunctions.number(() -> 1);
			case "false" -> ExpressionFunctions.number(() -> 0);
			case "pi", "PI" -> ExpressionFunctions.number(() -> (float) Math.PI);
			default -> names.apply(name);
		};
		if (node == null) {
			throw broken("nobody knows " + name);
		}
		return node;
	}

	/** What stands between the brackets behind the name of a function, up to the closing one. */
	private List<Node> arguments() {
		var arguments = new ArrayList<Node>();
		if (take(")")) {
			return arguments;
		}
		do {
			arguments.add(level(0));
		} while (take(","));
		expect(")");
		return arguments;
	}
}
