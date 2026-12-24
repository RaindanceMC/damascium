package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Reads one expression of an animation, like in OptiFine's cem_animation.txt, and turns it into {@link Terms}. Each method takes the text
 * from {@link #at} on that belongs to it.
 */
final class Grammar {
	/** Weakest first. Those in one line are worked out from left to right. */
	private static final List<List<String>> OPERATORS = List.of(List.of("||"), List.of("&&"), List.of("==", "!="),
			List.of("<=", ">=", "<", ">"), List.of("+", "-"), List.of("*", "/", "%"));
	/** How many parameters the functions have that always have the same number of them. */
	private static final Map<String, Integer> PARAMETERS = Map.ofEntries(Map.entry("sin", 1), Map.entry("cos", 1), Map.entry("tan", 1),
			Map.entry("asin", 1), Map.entry("acos", 1), Map.entry("atan", 1), Map.entry("atan2", 2), Map.entry("torad", 1),
			Map.entry("todeg", 1), Map.entry("clamp", 3), Map.entry("abs", 1), Map.entry("floor", 1), Map.entry("ceil", 1),
			Map.entry("exp", 1), Map.entry("frac", 1), Map.entry("log", 1), Map.entry("pow", 2), Map.entry("round", 1),
			Map.entry("signum", 1), Map.entry("sqrt", 1), Map.entry("fmod", 2), Map.entry("lerp", 3), Map.entry("between", 3),
			Map.entry("equals", 3), Map.entry("print", 3), Map.entry("printb", 3));
	/** How deep an expression may be nested. Deeper than anybody writes, and far from what a stack can take. */
	private static final int DEEPEST = 200;

	private final String text;
	private final Terms terms;
	private final Function<String, Term> variables;
	/** How far the text is read. */
	private int at;
	private int depth;

	private Grammar(String text, Terms terms, Function<String, Term> variables) {
		this.text = text;
		this.terms = terms;
		this.variables = variables;
	}

	/** @param variables gives the term for a name, or null */
	static Term read(String text, Terms terms, Function<String, Term> variables) {
		var grammar = new Grammar(text, terms, variables);
		var term = grammar.operation(0);
		if (grammar.next() != 0) {
			throw grammar.broken("does not expect " + grammar.next());
		}
		return term;
	}

	private Broken broken(String what) {
		return new Broken(what + " at " + at + " in " + text);
	}

	/** @return the next letter that is no space, or 0 at the end */
	private char next() {
		while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
			at++;
		}
		return at < text.length() ? text.charAt(at) : 0;
	}

	/** Goes on behind the word if it is next. */
	private boolean takes(String word) {
		next();
		if (!text.startsWith(word, at)) {
			return false;
		}
		at += word.length();
		return true;
	}

	private void expect(String word) {
		if (!takes(word)) {
			throw broken("misses " + word);
		}
	}

	/** @param level of the {@link #OPERATORS} that may be in it, and all that are stronger */
	private Term operation(int level) {
		if (level == OPERATORS.size()) {
			return sign();
		}
		var left = operation(level + 1);
		while (true) {
			var operator = OPERATORS.get(level).stream().filter(this::takes).findFirst();
			if (operator.isEmpty()) {
				return left;
			}
			left = terms.call(operator.get(), left, operation(level + 1));
		}
	}

	/** Reads a value with all signs before it. */
	private Term sign() {
		if (++depth > DEEPEST) {
			throw broken("is nested too deeply");
		}
		try {
			char next = next();
			// Not the beginning of !=, which nothing can start with
			if (next == '!') {
				at++;
				return terms.call("!", sign());
			}
			if (next == '-') {
				at++;
				return terms.call("-", terms.number(0), sign());
			}
			if (next == '+') {
				at++;
				return sign();
			}
			if (next == '(') {
				at++;
				var inner = operation(0);
				expect(")");
				return inner;
			}
			return Character.isDigit(next) || next == '.' ? number() : name();
		} finally {
			depth--;
		}
	}

	private Term number() {
		int from = at;
		while (at < text.length() && (isDigit(at) || text.charAt(at) == '.')) {
			at++;
		}
		skipExponent();
		try {
			return terms.number(Double.parseDouble(text.substring(from, at)));
		} catch (NumberFormatException nonsense) {
			throw broken("has no number like " + text.substring(from, at));
		}
	}

	/** Goes on behind something like e-10. Without digits the e belongs to a name. */
	private void skipExponent() {
		if (at == text.length() || Character.toLowerCase(text.charAt(at)) != 'e') {
			return;
		}
		int digits = at + 1;
		if (digits < text.length() && (text.charAt(digits) == '-' || text.charAt(digits) == '+')) {
			digits++;
		}
		if (isDigit(digits)) {
			at = digits;
			while (isDigit(at)) {
				at++;
			}
		}
	}

	private boolean isDigit(int index) {
		return index < text.length() && Character.isDigit(text.charAt(index));
	}

	private static boolean isInName(char letter) {
		return Character.isLetterOrDigit(letter) || letter == '_' || letter == '.' || letter == ':';
	}

	/** Reads a function, a constant or a variable. */
	private Term name() {
		int from = at;
		while (at < text.length() && isInName(text.charAt(at))) {
			at++;
		}
		if (from == at) {
			throw broken(at == text.length() ? "ends too early" : "does not expect " + text.charAt(at));
		}
		var name = text.substring(from, at);
		if (next() == '(') {
			at++;
			return function(name, parameters());
		}
		return switch (name) {
			case "pi" -> terms.number(Math.PI);
			case "true" -> terms.truth(true);
			case "false" -> terms.truth(false);
			default -> {
				var variable = variables.apply(name);
				if (variable == null) {
					throw broken("knows no " + name);
				}
				yield variable;
			}
		};
	}

	private List<Term> parameters() {
		var all = new ArrayList<Term>();
		if (takes(")")) {
			return all;
		}
		do {
			all.add(operation(0));
		} while (takes(","));
		expect(")");
		return all;
	}

	private Term function(String name, List<Term> of) {
		return switch (name) {
			case "if" -> choice(name, of);
			case "ifb" -> terms.asTruth(choice(name, of));
			case "min", "max" -> {
				if (of.isEmpty()) {
					throw broken(name + " of nothing");
				}
				yield of.stream().map(terms::asNumber).reduce((x, y) -> terms.call(name, x, y)).orElseThrow();
			}
			case "in" -> {
				if (of.size() < 2) {
					throw broken("in needs a value and something to look in");
				}
				yield of.stream().skip(1).map(value -> terms.call("==", of.getFirst(), value)).reduce((x, y) -> terms.call("||", x, y))
						.orElseThrow();
			}
			case "random" -> {
				if (of.size() > 1) {
					throw broken("random takes one seed");
				}
				yield of.isEmpty() ? terms.call("chance") : terms.call("random", of.getFirst());
			}
			default -> {
				var count = PARAMETERS.get(name);
				if (count == null) {
					throw broken("knows no function " + name);
				}
				if (count != of.size()) {
					throw broken(name + " takes " + count + " values, not " + of.size());
				}
				yield terms.call(name, of.toArray(Term[]::new));
			}
		};
	}

	/** Conditions, each with its value behind it, and at the end the value if none is met. */
	private Term choice(String name, List<Term> of) {
		if (of.size() < 3 || of.size() % 2 == 0) {
			throw broken(name + " needs a condition, a value and another value");
		}
		var result = of.getLast();
		for (int i = of.size() - 3; i >= 0; i -= 2) {
			result = terms.choice(of.get(i), of.get(i + 1), result);
		}
		return result;
	}
}
