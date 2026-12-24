package de.raindancer118.damascium.models;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * All terms of one model. Never makes the same one twice, and works out right away what does not depend on anything. Whole branches
 * disappear like that, because packs ask themselves in every line which version they were made for.
 */
final class Terms {
	static final Set<String> COMPARISONS = Set.of("<", "<=", ">", ">=", "==", "!=");
	/** Operators that do not care which side comes first. */
	private static final Set<String> EITHER_WAY = Set.of("+", "*", "==", "!=");
	/** Functions that give something else every time, or do something. */
	static final Set<String> LIVELY = Set.of("chance", "print", "printb");
	static final Map<String, Method> FUNCTIONS = Arrays.stream(Functions.class.getDeclaredMethods())
			.filter(method -> Modifier.isPublic(method.getModifiers()))
			.collect(Collectors.toUnmodifiableMap(Method::getName, method -> method));

	private record Key(Term.Kind kind, Object what, boolean isTruth, List<Integer> of) {}

	private final Map<Key, Term> known = new HashMap<>();
	private int count;

	Term number(double value) {
		return get(Term.Kind.CONSTANT, value, false);
	}

	Term truth(boolean value) {
		return get(Term.Kind.CONSTANT, value ? 1.0 : 0.0, true);
	}

	Term input(Method method) {
		return get(Term.Kind.INPUT, method.getName(), method.getReturnType() == boolean.class);
	}

	Term load(Place place) {
		return get(Term.Kind.LOAD, place, place.isTruth());
	}

	private Term get(Term.Kind kind, Object what, boolean isTruth, Term... of) {
		if (LIVELY.contains(what)) {
			return new Term(count++, kind, what, isTruth, of);
		}
		return known.computeIfAbsent(new Key(kind, what, isTruth, Arrays.stream(of).map(term -> term.id).toList()),
				key -> new Term(count++, kind, what, isTruth, of));
	}

	Term asNumber(Term term) {
		if (!term.isTruth) {
			return term;
		}
		return term.isConstant() ? number(term.value()) : choice(term, number(1), number(0));
	}

	Term asTruth(Term term) {
		return term.isTruth ? term : call("!=", term, number(0));
	}

	Term choice(Term question, Term yes, Term no) {
		question = asTruth(question);
		if (question.isConstant()) {
			return question.is(1) ? yes : no;
		}
		if (yes.isTruth != no.isTruth) {
			yes = asNumber(yes);
			no = asNumber(no);
		}
		return yes == no ? yes : get(Term.Kind.CHOICE, "", yes.isTruth, question, yes, no);
	}

	/** @param what an operator or a function with as many parameters */
	Term call(String what, Term... of) {
		return switch (what) {
			case "!" -> not(asTruth(of[0]));
			case "&&", "||" -> both(what, asTruth(of[0]), asTruth(of[1]));
			case "+", "-", "*", "/" -> calculate(what, asNumber(of[0]), asNumber(of[1]));
			case "%" -> call("rest", of);
			case "pow" -> power(asNumber(of[0]), asNumber(of[1]));
			default -> COMPARISONS.contains(what) ? compare(what, asNumber(of[0]), asNumber(of[1])) : function(what, of);
		};
	}

	private Term not(Term term) {
		if (term.isConstant()) {
			return truth(term.is(0));
		}
		return term.what.equals("!") ? term.of[0] : get(Term.Kind.CALL, "!", true, term);
	}

	private Term both(String what, Term left, Term right) {
		// true || x and false && x are known, the others are x
		boolean decides = what.equals("||");
		if (left.isConstant()) {
			return left.is(decides ? 1 : 0) ? left : right;
		}
		if (right.isConstant()) {
			return right.is(decides ? 1 : 0) ? right : left;
		}
		return left == right ? left : get(Term.Kind.CALL, what, true, left, right);
	}

	private Term calculate(String what, Term left, Term right) {
		if (left.isConstant() && right.isConstant()) {
			double x = left.value();
			double y = right.value();
			return number(switch (what) {
				case "+" -> x + y;
				case "-" -> x - y;
				case "*" -> x * y;
				default -> x / y;
			});
		}
		var simple = switch (what) {
			case "+" -> simpleSum(left, right);
			case "-" -> right.is(0) ? left : null;
			case "*" -> simpleProduct(left, right);
			// The processor multiplies much faster than it divides
			default -> right.isConstant() && !right.is(0) ? calculate("*", left, number(1 / right.value())) : null;
		};
		return simple == null ? ordered(what, false, left, right) : simple;
	}

	/** @return null if both sides matter */
	private static Term simpleSum(Term left, Term right) {
		if (left.is(0)) {
			return right;
		}
		return right.is(0) ? left : null;
	}

	/** @return null if both sides matter */
	private Term simpleProduct(Term left, Term right) {
		// Packs switch parts of a sum off like that
		if (left.is(0) || right.is(0)) {
			return number(0);
		}
		if (left.is(1)) {
			return right;
		}
		return right.is(1) ? left : null;
	}

	private Term power(Term x, Term y) {
		if (y.is(1)) {
			return x;
		}
		if (y.is(2) && !x.isConstant()) {
			return calculate("*", x, x);
		}
		if (y.is(3) && !x.isConstant()) {
			return calculate("*", calculate("*", x, x), x);
		}
		return y.is(0.5) ? function("sqrt", x) : function("pow", x, y);
	}

	private Term compare(String what, Term left, Term right) {
		if (left.isConstant() && right.isConstant()) {
			double x = left.value();
			double y = right.value();
			return truth(switch (what) {
				case "<" -> x < y;
				case "<=" -> x <= y;
				case ">" -> x > y;
				case ">=" -> x >= y;
				case "==" -> (float) x == (float) y;
				default -> (float) x != (float) y;
			});
		}
		return ordered(what, true, left, right);
	}

	/** Sorts the sides, so that a + b and b + a are the same term. */
	private Term ordered(String what, boolean isTruth, Term left, Term right) {
		return EITHER_WAY.contains(what) && right.id < left.id ? get(Term.Kind.CALL, what, isTruth, right, left)
				: get(Term.Kind.CALL, what, isTruth, left, right);
	}

	private Term function(String name, Term... of) {
		var method = FUNCTIONS.get(name);
		var types = method.getParameterTypes();
		var given = new Term[of.length];
		for (int i = 0; i < of.length; i++) {
			given[i] = types[i] == boolean.class ? asTruth(of[i]) : asNumber(of[i]);
		}
		if (given.length > 0 && Arrays.stream(given).allMatch(Term::isConstant) && !LIVELY.contains(name)) {
			return result(method, given);
		}
		return get(Term.Kind.CALL, name, method.getReturnType() == boolean.class, given);
	}

	/** Calls a function right now. */
	private Term result(Method method, Term[] constants) {
		var values = Arrays.stream(constants).map(term -> term.isTruth ? (Object) term.is(1) : term.what).toArray();
		try {
			var result = method.invoke(null, values);
			return result instanceof Boolean truth ? truth(truth) : number((Double) result);
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}
