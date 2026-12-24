package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.PackException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The formulas behind the uniforms that a pack defines itself.
 *
 * <p>Everything is a vector of floats, a boolean is 0 or 1. Which functions there are and that "and" binds as strong as "or" comes
 * from Iris (IrisFunctions, IrisOptions, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
final class Expression {
	/** The result is only valid until the next call. */
	interface Node {
		float[] get();
	}

	/** A plain number. In front of smooth it is only a name for what gets smoothed. */
	private record Literal(float[] value) implements Node {
		@Override
		public float[] get() {
			return value;
		}
	}

	/** Packs come from anywhere, none of them may fill the stack. */
	private static final int DEEPEST = 200;
	private static final int LONGEST = 2000;
	private static final String[][] LEVELS = {{"&&", "||"}, {"==", "!=", "\u2260", "<=", "\u2264", ">=", "\u2265", "<", ">"}, {"+", "-"},
		{"*", "/", "%"}};
	private static final Map<String, DoubleUnaryOperator> ONE = Map.ofEntries(Map.entry("torad", Math::toRadians),
			Map.entry("radians", Math::toRadians), Map.entry("todeg", Math::toDegrees), Map.entry("degrees", Math::toDegrees),
			Map.entry("sin", Math::sin), Map.entry("cos", Math::cos), Map.entry("tan", Math::tan), Map.entry("asin", Math::asin),
			Map.entry("acos", Math::acos), Map.entry("atan", Math::atan), Map.entry("exp", Math::exp), Map.entry("log", Math::log),
			Map.entry("exp2", a -> Math.pow(2, a)), Map.entry("log2", a -> Math.log(a) / Math.log(2)), Map.entry("log10", Math::log10),
			Map.entry("exp10", a -> Math.pow(10, a)), Map.entry("sqrt", Math::sqrt), Map.entry("abs", Math::abs),
			Map.entry("sign", Math::signum), Map.entry("signum", Math::signum), Map.entry("floor", Math::floor),
			Map.entry("ceil", Math::ceil), Map.entry("frac", a -> a - Math.floor(a)), Map.entry("fract", a -> a - Math.floor(a)),
			Map.entry("round", a -> (double) Math.round(a)), Map.entry("toInt", a -> (double) (int) a), Map.entry("toFloat", a -> a));
	private static final Map<String, DoubleBinaryOperator> TWO = Map.of("edge", (edge, a) -> a < edge ? 0 : 1, "atan", Math::atan2, "atan2",
			Math::atan2, "pow", Math::pow, "fmod", (a, b) -> a - b * Math.floor(a / b), "mod", (a, b) -> a - b * Math.floor(a / b), "log",
			(a, b) -> Math.log(b) / Math.log(a));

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

	private Node level(int level) {
		if (level == LEVELS.length) {
			return single();
		}
		var left = level(level + 1);
		while (true) {
			String found = null;
			for (String operator : LEVELS[level]) {
				if (found == null && take(operator)) {
					found = operator;
				}
			}
			if (found == null) {
				return left;
			}
			if (++operations > LONGEST) {
				throw broken("too long");
			}
			left = operation(found, left, level(level + 1));
		}
	}

	private static Node operation(String operator, Node left, Node right) {
		return switch (operator) {
			case "&&" -> number(() -> left.get()[0] != 0 && right.get()[0] != 0 ? 1 : 0);
			case "||" -> number(() -> left.get()[0] != 0 || right.get()[0] != 0 ? 1 : 0);
			case "==" -> number(() -> isSame(left.get(), right.get()) ? 1 : 0);
			case "!=", "\u2260" -> number(() -> isSame(left.get(), right.get()) ? 0 : 1);
			case "<=", "\u2264" -> number(() -> left.get()[0] <= right.get()[0] ? 1 : 0);
			case ">=", "\u2265" -> number(() -> left.get()[0] >= right.get()[0] ? 1 : 0);
			case "<" -> number(() -> left.get()[0] < right.get()[0] ? 1 : 0);
			case ">" -> number(() -> left.get()[0] > right.get()[0] ? 1 : 0);
			case "+" -> each(left, right, Double::sum);
			case "-" -> each(left, right, (a, b) -> a - b);
			case "*" -> each(left, right, (a, b) -> a * b);
			case "/" -> each(left, right, (a, b) -> a / b);
			default -> each(left, right, (a, b) -> a % b);
		};
	}

	/** Unlike in Arrays.equals 0 and -0 are the same. */
	private static boolean isSame(float[] a, float[] b) {
		boolean same = a.length == b.length;
		for (int i = 0; i < a.length && same; i++) {
			same = a[i] == b[i];
		}
		return same;
	}

	private interface Number {
		float get();
	}

	private static Node number(Number number) {
		var result = new float[1];
		return () -> {
			result[0] = number.get();
			return result;
		};
	}

	/** A single number counts for all parts of a vector. */
	private static Node each(Node left, Node right, DoubleBinaryOperator operator) {
		var results = new float[5][];
		return () -> {
			float[] a = left.get();
			float[] b = right.get();
			int size = Math.max(a.length, b.length);
			float[] result = results[size] == null ? results[size] = new float[size] : results[size];
			for (int i = 0; i < size; i++) {
				result[i] = (float) operator.applyAsDouble(a[a.length == 1 ? 0 : i], b[b.length == 1 ? 0 : i]);
			}
			return result;
		};
	}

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
			return number(() -> node.get()[0] == 0 ? 1 : 0);
		}
		if (take("-")) {
			return each(single(), number(() -> -1), (a, b) -> a * b);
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
			int part = "xrs0ygt1zbp2waq3".indexOf(at < text.length() ? text.charAt(at++) : ' ');
			if (part < 0) {
				throw broken("no part of a vector behind the point");
			}
			node = part(node, part / 4);
		}
		return node;
	}

	/** A number of a vector, or a column of a matrix */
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
			var arguments = new ArrayList<Node>();
			if (!take(")")) {
				do {
					arguments.add(level(0));
				} while (take(","));
				expect(")");
			}
			return call(name, arguments);
		}
		var node = switch (name) {
			case "true" -> number(() -> 1);
			case "false" -> number(() -> 0);
			case "pi", "PI" -> number(() -> (float) Math.PI);
			default -> names.apply(name);
		};
		if (node == null) {
			throw broken("nobody knows " + name);
		}
		return node;
	}

	private Node call(String name, List<Node> with) {
		int count = with.size();
		if (count == 1 && ONE.containsKey(name)) {
			var operator = ONE.get(name);
			return each(with.getFirst(), new Literal(new float[1]), (a, b) -> operator.applyAsDouble(a));
		}
		if (count == 2 && TWO.containsKey(name)) {
			return each(with.get(0), with.get(1), TWO.get(name));
		}
		if (count >= 2 && (name.equals("min") || name.equals("max"))) {
			DoubleBinaryOperator operator = name.equals("min") ? Math::min : Math::max;
			return with.stream().reduce((a, b) -> each(a, b, operator)).orElseThrow();
		}
		if (name.equals("clamp") && count == 3) {
			return each(each(with.get(0), with.get(1), Math::max), with.get(2), Math::min);
		}
		if (name.equals("mix") && count == 3) {
			var part = with.get(2);
			return number(() -> {
				float from = with.get(0).get()[0];
				return from + (with.get(1).get()[0] - from) * part.get()[0];
			});
		}
		if (name.equals("if") && count >= 3 && count % 2 == 1) {
			return () -> {
				for (int i = 0; i + 1 < count; i += 2) {
					if (with.get(i).get()[0] != 0) {
						return with.get(i + 1).get();
					}
				}
				return with.getLast().get();
			};
		}
		if (name.equals("in") && count >= 2) {
			return number(() -> {
				float value = with.getFirst().get()[0];
				for (int i = 1; i < count; i++) {
					if (with.get(i).get()[0] == value) {
						return 1;
					}
				}
				return 0;
			});
		}
		if (name.equals("between") && count == 3) {
			return number(() -> {
				float value = with.get(0).get()[0];
				return value >= with.get(1).get()[0] && value <= with.get(2).get()[0] ? 1 : 0;
			});
		}
		if (name.equals("equals") && count == 3) {
			return number(() -> Math.abs(with.get(0).get()[0] - with.get(1).get()[0]) <= with.get(2).get()[0] ? 1 : 0);
		}
		if (name.equals("random") && (count == 0 || count == 2)) {
			return number(() -> {
				float part = ThreadLocalRandom.current().nextFloat();
				return count == 0 ? part : with.get(0).get()[0] + part * (with.get(1).get()[0] - with.get(0).get()[0]);
			});
		}
		if (name.equals("randomInt") && count <= 2) {
			return number(() -> {
				var random = ThreadLocalRandom.current();
				int from = count == 2 ? (int) with.get(0).get()[0] : 0;
				int to = count == 0 ? 0 : (int) with.getLast().get()[0];
				return count == 0 ? random.nextInt() : to > from ? random.nextInt(from, to) : from;
			});
		}
		if (name.equals("smooth") && count >= 1 && count <= 4) {
			return smooth(with);
		}
		if (name.startsWith("vec") && name.length() == 4 && count == name.charAt(3) - '0') {
			var result = new float[count];
			return () -> {
				for (int i = 0; i < count; i++) {
					result[i] = with.get(i).get()[0];
				}
				return result;
			};
		}
		throw broken("no function " + name + " with " + count + " arguments");
	}

	/** smooth(value), smooth(value, up and down) or smooth(value, up, down), each also with a number in front */
	private Node smooth(List<Node> with) {
		int value = with.size() > 1 && with.getFirst() instanceof Literal ? 1 : 0;
		var smooth = new SmoothedValue();
		return number(() -> {
			float up = with.size() > value + 1 ? with.get(value + 1).get()[0] : 1;
			float down = with.size() > value + 2 ? with.get(value + 2).get()[0] : up;
			return smooth.follow(with.get(value).get()[0], up, down, seconds.get());
		});
	}
}
