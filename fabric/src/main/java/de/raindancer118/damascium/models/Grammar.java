package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Reads one expression. */
final class Grammar {
	/** Weakest first. Those in one line are worked out from left to right. */
	private static final List<List<String>> OPERATORS = List.of(List.of("||"), List.of("&&"), List.of("==", "!="),
			List.of("<=", ">=", "<", ">"), List.of("+", "-"), List.of("*", "/", "%"));
	private static final Map<String, Integer> PARAMETERS = Map.ofEntries(Map.entry("sin", 1), Map.entry("cos", 1), Map.entry("tan", 1),
			Map.entry("asin", 1), Map.entry("acos", 1), Map.entry("atan", 1), Map.entry("atan2", 2), Map.entry("torad", 1),
			Map.entry("todeg", 1), Map.entry("clamp", 3), Map.entry("abs", 1), Map.entry("floor", 1), Map.entry("ceil", 1),
			Map.entry("exp", 1), Map.entry("frac", 1), Map.entry("log", 1), Map.entry("pow", 2), Map.entry("round", 1),
			Map.entry("signum", 1), Map.entry("sqrt", 1), Map.entry("fmod", 2), Map.entry("lerp", 3), Map.entry("between", 3),
			Map.entry("equals", 3), Map.entry("print", 3), Map.entry("printb", 3));
	/** Deeper than anybody writes, and far from what a stack can take. */
	private static final int DEEPEST = 200;

	private final String text;
	private final Terms terms;
	private final Function<String, Term> variables;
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
		while (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '.')) {
			at++;
		}
		if (at < text.length() && (text.charAt(at) == 'e' || text.charAt(at) == 'E')) {
			int exponent = at + 1;
			if (exponent < text.length() && (text.charAt(exponent) == '-' || text.charAt(exponent) == '+')) {
				exponent++;
			}
			if (exponent < text.length() && Character.isDigit(text.charAt(exponent))) {
				at = exponent;
				while (at < text.length() && Character.isDigit(text.charAt(at))) {
					at++;
				}
			}
		}
		try {
			return terms.number(Double.parseDouble(text.substring(from, at)));
		} catch (NumberFormatException nonsense) {
			throw broken("has no number like " + text.substring(from, at));
		}
	}

	private static boolean isInName(char letter) {
		return Character.isLetterOrDigit(letter) || letter == '_' || letter == '.' || letter == ':';
	}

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
		switch (name) {
			case "if", "ifb" -> {
				if (of.size() < 3 || of.size() % 2 == 0) {
					throw broken(name + " needs a condition, a value and another value");
				}
				var result = of.getLast();
				for (int i = of.size() - 3; i >= 0; i -= 2) {
					result = terms.choice(of.get(i), of.get(i + 1), result);
				}
				return name.equals("ifb") ? terms.asTruth(result) : result;
			}
			case "min", "max" -> {
				if (of.isEmpty()) {
					throw broken(name + " of nothing");
				}
				return of.stream().map(terms::asNumber).reduce((x, y) -> terms.call(name, x, y)).orElseThrow();
			}
			case "in" -> {
				if (of.size() < 2) {
					throw broken("in needs a value and something to look in");
				}
				return of.stream().skip(1).map(value -> terms.call("==", of.getFirst(), value)).reduce((x, y) -> terms.call("||", x, y))
						.orElseThrow();
			}
			case "random" -> {
				if (of.size() > 1) {
					throw broken("random takes one seed");
				}
				return of.isEmpty() ? terms.call("chance") : terms.call("random", of.getFirst());
			}
			default -> {
				var parameters = PARAMETERS.get(name);
				if (parameters == null || parameters != of.size()) {
					throw broken(
							parameters == null ? "knows no function " + name : name + " takes " + parameters + " values, not " + of.size());
				}
				return terms.call(name, of.toArray(Term[]::new));
			}
		}
	}
}
