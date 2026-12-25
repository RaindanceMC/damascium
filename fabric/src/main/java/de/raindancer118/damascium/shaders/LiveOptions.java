package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Options that become uniforms while somebody moves their sliders, so that the picture follows at once and nothing has to be compiled for
 * it. Afterwards the pack is translated again with the values written down, which is faster to draw.
 *
 * <p>That works for a number that programs calculate with. Conditions of the preprocessor are decided with the value of now, so it may only
 * become one that decides all of them the same way. A "const" that is made of it becomes a variable. Where GLSL or a .properties file wants
 * to know the value for good, it is written down as always.
 */
public final class LiveOptions {
	/** In front of the option in the name of the uniform. */
	static final String PREFIX = "damascium_option_";
	private static final Pattern NUMBER = Pattern.compile("[-+]?(\\d+\\.?\\d*|\\.\\d+)[fF]?");
	private static final Pattern NAME = Pattern.compile("\\w+");
	/** The lines of shaders.properties that only name options. */
	private static final Pattern MENU = Pattern.compile("\\s*(screen|sliders|profile)\\b.*");

	/** What a condition was with the values of now. */
	private record Decision(List<Token> condition, boolean holds) {}

	private static final class Value {
		final boolean isInteger;
		/** As the pack would write it. */
		volatile String text;
		volatile float number;

		Value(String text, boolean isInteger) {
			this.isInteger = isInteger;
			set(text);
		}

		void set(String text) {
			this.text = text;
			number = Float.parseFloat(text);
		}
	}

	/** By the name of the uniform. */
	private final Map<String, Value> values = new ConcurrentHashMap<>();
	private final Set<Decision> decisions = ConcurrentHashMap.newKeySet();
	/** Those that turned out to be needed as constants. */
	private final Set<String> fixed = ConcurrentHashMap.newKeySet();

	/** Adds an option if all of its values are numbers. */
	void add(Option option, String value) {
		boolean isNumber = !option.toggle() && !option.constant() && NUMBER.matcher(value).matches()
				&& option.values().stream().allMatch(other -> NUMBER.matcher(other).matches());
		if (isNumber) {
			values.put(PREFIX + option.name(),
					new Value(value, isWhole(value) && option.values().stream().allMatch(LiveOptions::isWhole)));
		}
	}

	private static boolean isWhole(String number) {
		return number.chars().allMatch(c -> c >= '0' && c <= '9' || c == '-' || c == '+');
	}

	/** @param properties a file that is read only once, so nothing that it names can change. May be null */
	void fixNamesIn(String properties) {
		if (properties == null || values.isEmpty()) {
			return;
		}
		boolean isMenu = false;
		boolean goesOn = false;
		for (var line : SourceFile.splitLines(properties)) {
			isMenu = goesOn ? isMenu : MENU.matcher(line).matches();
			goesOn = line.endsWith("\\");
			if (!isMenu) {
				NAME.matcher(line).results().forEach(name -> values.remove(PREFIX + name.group()));
			}
		}
	}

	/** Not even its number may change, for a reason that no file tells. */
	void fix(String option) {
		values.remove(PREFIX + option);
	}

	/** @return what stands in the programs instead of the value of an option, null if the value itself does */
	String uniform(String option) {
		return values.containsKey(PREFIX + option) ? PREFIX + option : null;
	}

	private Value value(Token token) {
		return token.isName() && token.text().startsWith(PREFIX) ? values.get(token.text()) : null;
	}

	/** Decides a condition and remembers how, see {@link Condition#test}. */
	boolean test(List<Token> condition, Warnings warnings, String place) {
		if (values.isEmpty() || condition.stream().allMatch(token -> value(token) == null)) {
			return Condition.test(condition, warnings, place);
		}
		boolean holds = Condition.test(filled(condition, Map.of()), warnings, place);
		decisions.add(new Decision(List.copyOf(condition), holds));
		return holds;
	}

	/** @param next values that count instead of those of now, by the name of the uniform */
	private List<Token> filled(List<Token> condition, Map<String, String> next) {
		var filled = new ArrayList<Token>();
		for (var token : condition) {
			var value = value(token);
			filled.addAll(value == null ? List.of(token) : Lexer.spaced(next.getOrDefault(token.text(), value.text)));
		}
		return filled;
	}

	/** @return the program with a uniform for each option that it calculates with */
	Preprocessor.Result declared(Preprocessor.Result program) {
		if (values.isEmpty()) {
			return program;
		}
		var body = new ArrayList<>(program.tokens());
		var used = new TreeSet<String>();
		body.forEach(token -> {
			if (value(token) != null) {
				used.add(token.text());
			}
		});
		if (used.isEmpty()) {
			return program;
		}
		fixed.addAll(neededAsConstants(body, variables(body)));
		var tokens = new ArrayList<Token>();
		for (var name : used) {
			var declaration = Lexer.tokens("uniform " + (values.get(name).isInteger ? "int " : "float ") + name + ";");
			declaration[0] = declaration[0].behind(Token.LINE);
			tokens.addAll(List.of(declaration));
		}
		tokens.addAll(body);
		return new Preprocessor.Result(program.version(), program.extensions(), tokens);
	}

	/**
	 * Takes the "const" away from everything that is made of an option.
	 * @return what each of these variables is made of
	 */
	private Map<String, Set<String>> variables(List<Token> body) {
		var variables = new HashMap<String, Set<String>>();
		for (int i = 0; i < body.size(); i++) {
			if (!body.get(i).is("const")) {
				continue;
			}
			int end = i + 1;
			// A const parameter has no end of its own, the function begins behind it
			while (end < body.size() && !body.get(end).is(";") && !(body.get(end).is("{") && body.get(end - 1).is(")"))) {
				end++;
			}
			var options = optionsIn(body, i + 1, end, variables);
			if (options.isEmpty()) {
				continue;
			}
			for (int at = i + 1; at < end; at++) {
				if (body.get(at).isName() && isSetTo(body, at + 1)) {
					variables.merge(body.get(at).text(), options, LiveOptions::both);
					if (Directives.isSetting(body.get(at).text())) {
						fixed.addAll(options);
					}
				}
			}
			body.set(i + 1, body.get(i + 1).behind(body.get(i).gap()));
			body.remove(i);
		}
		return variables;
	}

	/** Whether "=" comes next, or the size of an array and then "=". */
	private static boolean isSetTo(List<Token> body, int at) {
		if (at < body.size() && body.get(at).is("[")) {
			while (at < body.size() && !body.get(at).is("]") && !body.get(at).is(";")) {
				at++;
			}
			at++;
		}
		return at < body.size() && body.get(at).is("=");
	}

	private static Set<String> both(Set<String> some, Set<String> others) {
		var all = new TreeSet<>(some);
		all.addAll(others);
		return all;
	}

	private Set<String> optionsIn(List<Token> body, int from, int to, Map<String, Set<String>> variables) {
		var options = new TreeSet<String>();
		for (var token : body.subList(from, to)) {
			if (value(token) != null) {
				options.add(token.text());
			} else if (token.isName()) {
				options.addAll(variables.getOrDefault(token.text(), Set.of()));
			}
		}
		return options;
	}

	/** Sizes of arrays, labels and layouts. An index looks like a size, so it counts as well. */
	private Set<String> neededAsConstants(List<Token> body, Map<String, Set<String>> variables) {
		var needed = new TreeSet<String>();
		int brackets = 0;
		boolean isConstant = false;
		for (int i = 0; i < body.size(); i++) {
			switch (body.get(i).text()) {
				case "case", "layout" -> isConstant = true;
				case ":", ")", ";" -> isConstant = false;
				case "[" -> brackets++;
				case "]" -> brackets--;
				default -> {
					if (isConstant || brackets > 0) {
						needed.addAll(optionsIn(body, i, i + 1, variables));
					}
				}
			}
		}
		return needed;
	}

	/**
	 * After all programs of a dimension went through {@link #declared}.
	 * @return whether some options have to be constants after all, then the programs have to be read again
	 */
	boolean settle() {
		if (fixed.isEmpty()) {
			return false;
		}
		values.keySet().removeAll(fixed);
		fixed.clear();
		decisions.clear();
		return true;
	}

	/**
	 * @param changes values by option. Whatever is no uniform is not looked at
	 * @return false if the programs would have to be others, then nothing has changed
	 */
	boolean change(Map<String, String> changes) {
		var next = new HashMap<String, String>();
		for (var change : changes.entrySet()) {
			var value = values.get(PREFIX + change.getKey());
			if (value == null) {
				continue;
			}
			if (!NUMBER.matcher(change.getValue()).matches() || value.isInteger && !isWhole(change.getValue())) {
				return false;
			}
			next.put(PREFIX + change.getKey(), change.getValue());
		}
		var quiet = new Warnings();
		for (var decision : decisions) {
			if (Condition.test(filled(decision.condition, next), quiet, "") != decision.holds) {
				return false;
			}
		}
		next.forEach((name, text) -> values.get(name).set(text));
		return true;
	}

	/** The names of all uniforms. Only complete once a dimension was read. */
	public Set<String> names() {
		return Set.copyOf(values.keySet());
	}

	public boolean isInteger(String uniform) {
		return values.get(uniform).isInteger;
	}

	public float number(String uniform) {
		return values.get(uniform).number;
	}
}
