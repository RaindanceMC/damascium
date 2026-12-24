package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shading.Expression.Literal;
import de.raindancer118.damascium.shading.Expression.Node;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;

/**
 * What the operators and functions of an {@link Expression} calculate. Most of them work on each part of a vector, those with a condition
 * only look at the first one.
 *
 * <p>Arguments may have a memory, like "smooth", so each of them is asked only once per result.
 */
final class ExpressionFunctions {
	/** Calculates a single number. */
	interface Calculation {
		float get();
	}

	/** Functions of one number. */
	private static final Map<String, DoubleUnaryOperator> OF_ONE = Map.ofEntries(Map.entry("torad", Math::toRadians),
			Map.entry("radians", Math::toRadians), Map.entry("todeg", Math::toDegrees), Map.entry("degrees", Math::toDegrees),
			Map.entry("sin", Math::sin), Map.entry("cos", Math::cos), Map.entry("tan", Math::tan), Map.entry("asin", Math::asin),
			Map.entry("acos", Math::acos), Map.entry("atan", Math::atan), Map.entry("exp", Math::exp), Map.entry("log", Math::log),
			Map.entry("exp2", a -> Math.pow(2, a)), Map.entry("log2", a -> Math.log(a) / Math.log(2)), Map.entry("log10", Math::log10),
			Map.entry("exp10", a -> Math.pow(10, a)), Map.entry("sqrt", Math::sqrt), Map.entry("abs", Math::abs),
			Map.entry("sign", Math::signum), Map.entry("signum", Math::signum), Map.entry("floor", Math::floor),
			Map.entry("ceil", Math::ceil), Map.entry("frac", a -> a - Math.floor(a)), Map.entry("fract", a -> a - Math.floor(a)),
			Map.entry("round", a -> (double) Math.round(a)), Map.entry("toInt", a -> (double) (int) a), Map.entry("toFloat", a -> a));
	/** Functions of two numbers. "log" has its base in front. */
	private static final Map<String, DoubleBinaryOperator> OF_TWO = Map.of("edge", (edge, a) -> a < edge ? 0 : 1, "atan", Math::atan2,
			"atan2",
			Math::atan2, "pow", Math::pow, "fmod", (a, b) -> a - b * Math.floor(a / b), "mod", (a, b) -> a - b * Math.floor(a / b), "log",
			(a, b) -> Math.log(b) / Math.log(a));

	private ExpressionFunctions() {}

	static Node operation(String operator, Node left, Node right) {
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

	/** A node with a single number, false is 0 and true is 1. */
	static Node number(Calculation calculation) {
		var result = new float[1];
		return () -> {
			result[0] = calculation.get();
			return result;
		};
	}

	/** A single number counts for all parts of a vector or matrix. */
	static Node each(Node left, Node right, DoubleBinaryOperator operator) {
		// Which size it has is only known once somebody asks, and then it stays like that
		var last = new float[][] {new float[1]};
		return () -> {
			float[] a = left.get();
			float[] b = right.get();
			int size = Math.max(a.length, b.length);
			float[] result = last[0].length == size ? last[0] : (last[0] = new float[size]);
			for (int i = 0; i < size; i++) {
				result[i] = (float) operator.applyAsDouble(part(a, i), part(b, i));
			}
			return result;
		};
	}

	/** Nobody checks a pack for vectors of different sizes, so what one of them lacks is 0. */
	private static float part(float[] values, int index) {
		return values.length == 1 ? values[0] : index < values.length ? values[index] : 0;
	}

	/**
	 * @param with the arguments
	 * @param seconds how long the last picture took
	 * @return null if there is no such function with so many arguments
	 */
	static Node call(String name, List<Node> with, Supplier<Float> seconds) {
		int count = with.size();
		if (count == 1 && OF_ONE.containsKey(name)) {
			var operator = OF_ONE.get(name);
			return each(with.getFirst(), new Literal(new float[1]), (a, unused) -> operator.applyAsDouble(a));
		}
		if (count == 2 && OF_TWO.containsKey(name)) {
			return each(with.get(0), with.get(1), OF_TWO.get(name));
		}
		return switch (name) {
			case "min" -> count < 2 ? null : reduce(with, Math::min);
			case "max" -> count < 2 ? null : reduce(with, Math::max);
			case "clamp" -> count != 3 ? null : each(each(with.get(0), with.get(1), Math::max), with.get(2), Math::min);
			case "mix" -> count != 3 ? null : mix(with.get(0), with.get(1), with.get(2));
			case "if" -> count < 3 || count % 2 == 0 ? null : firstTrue(with);
			case "in" -> count < 2 ? null : isAmong(with);
			case "between" -> count != 3 ? null : isBetween(with.get(0), with.get(1), with.get(2));
			case "equals" -> count != 3 ? null : isClose(with.get(0), with.get(1), with.get(2));
			case "random" -> count != 0 && count != 2 ? null : random(with);
			case "randomInt" -> count > 2 ? null : randomInt(with);
			case "smooth" -> count < 1 || count > 4 ? null : smooth(with, seconds);
			default -> name.equals("vec" + count) ? vector(with) : null;
		};
	}

	private static Node reduce(List<Node> with, DoubleBinaryOperator operator) {
		return with.stream().reduce((a, b) -> each(a, b, operator)).orElseThrow();
	}

	private static Node mix(Node from, Node to, Node share) {
		return number(() -> {
			float start = from.get()[0];
			return start + (to.get()[0] - start) * share.get()[0];
		});
	}

	/** Pairs of a condition and its result, and one more result if no condition is true. */
	private static Node firstTrue(List<Node> with) {
		return () -> {
			for (int i = 0; i + 1 < with.size(); i += 2) {
				if (with.get(i).get()[0] != 0) {
					return with.get(i + 1).get();
				}
			}
			return with.getLast().get();
		};
	}

	/** Whether the first one is among the others. */
	private static Node isAmong(List<Node> with) {
		return number(() -> {
			float value = with.getFirst().get()[0];
			for (int i = 1; i < with.size(); i++) {
				if (with.get(i).get()[0] == value) {
					return 1;
				}
			}
			return 0;
		});
	}

	private static Node isBetween(Node node, Node least, Node most) {
		return number(() -> {
			float value = node.get()[0];
			return value >= least.get()[0] && value <= most.get()[0] ? 1 : 0;
		});
	}

	private static Node isClose(Node one, Node other, Node most) {
		return number(() -> Math.abs(one.get()[0] - other.get()[0]) <= most.get()[0] ? 1 : 0);
	}

	/** @param with where it begins and ends, or nothing for 0 to 1 */
	private static Node random(List<Node> with) {
		if (with.isEmpty()) {
			return number(() -> ThreadLocalRandom.current().nextFloat());
		}
		return number(() -> {
			float share = ThreadLocalRandom.current().nextFloat();
			return with.get(0).get()[0] + share * (with.get(1).get()[0] - with.get(0).get()[0]);
		});
	}

	/** @param with where it begins and ends, only the end, or nothing for any number at all */
	private static Node randomInt(List<Node> with) {
		if (with.isEmpty()) {
			return number(() -> ThreadLocalRandom.current().nextInt());
		}
		return number(() -> {
			int from = with.size() == 2 ? (int) with.get(0).get()[0] : 0;
			int to = (int) with.getLast().get()[0];
			return to > from ? ThreadLocalRandom.current().nextInt(from, to) : from;
		});
	}

	/** smooth(value), smooth(value, up and down) or smooth(value, up, down), each also with a number in front. */
	private static Node smooth(List<Node> with, Supplier<Float> seconds) {
		int value = with.size() > 1 && with.getFirst() instanceof Literal ? 1 : 0;
		var smooth = new SmoothedValue();
		return number(() -> {
			float up = with.size() > value + 1 ? with.get(value + 1).get()[0] : 1;
			float down = with.size() > value + 2 ? with.get(value + 2).get()[0] : up;
			return smooth.follow(with.get(value).get()[0], up, down, seconds.get());
		});
	}

	private static Node vector(List<Node> with) {
		var result = new float[with.size()];
		return () -> {
			for (int i = 0; i < result.length; i++) {
				result[i] = with.get(i).get()[0];
			}
			return result;
		};
	}
}
