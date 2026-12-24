// The rules which lines count as an option come from Iris (OptionAnnotatedSource, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The options in the sources of a pack, and the values that the player chose for them. */
public final class Options {
	/** Only these may be changed when they are a "const", everything else could be needed as it is */
	private static final Set<String> CONSTANTS = new HashSet<>(List.of("shadowMapResolution", "shadowDistance", "voxelDistance",
			"shadowDistanceRenderMul", "entityShadowDistanceMul", "shadowIntervalSize", "generateShadowMipmap", "generateShadowColorMipmap",
			"shadowHardwareFiltering", "shadowtexMipmap", "shadowtex0Mipmap", "shadowtex1Mipmap", "shadowtexNearest", "shadowtex0Nearest",
			"shadowtex1Nearest", "shadow0MinMagNearest", "shadow1MinMagNearest", "wetnessHalflife", "drynessHalflife",
			"eyeBrightnessHalflife",
			"centerDepthHalflife", "sunPathRotation", "ambientOcclusionLevel", "superSamplingLevel", "noiseTextureResolution"));
	private static final Pattern FIRST_COMMENT = Pattern.compile("//+");

	static {
		for (int i = 0; i < 8; i++) {
			for (String name : List.of("shadowcolor", "shadowColor")) {
				CONSTANTS.add(name + i + "Mipmap");
				CONSTANTS.add(name + i + "Nearest");
				CONSTANTS.add(name + i + "MinMagNearest");
			}
			CONSTANTS.add("shadowHardwareFiltering" + i);
		}
	}

	/** An option at one place in a file */
	private record Line(int row, Option option) {}

	private final Map<String, List<Line>> lines = new HashMap<>();
	private final Map<String, Option> options = new LinkedHashMap<>();
	private final Map<String, String> changed = new HashMap<>();

	/** @param saved the values from the settings file of the pack, unknown names are ignored */
	Options(Collection<SourceFile> files, Map<String, String> saved, Warnings warnings) {
		var asked = new HashSet<String>();
		for (var file : files) {
			scan(file, asked);
		}
		var unclear = new HashSet<String>();
		for (var file : files) {
			for (var line : lines.getOrDefault(file.path(), List.of())) {
				var option = line.option;
				if (option.toggle() && !option.constant() && !asked.contains(option.name())) {
					continue;
				}
				var known = options.get(option.name());
				if (known == null || known.standard().equals(option.standard()) && known.comment().isEmpty()) {
					options.put(option.name(), option);
				} else if (!known.standard().equals(option.standard())) {
					unclear.add(option.name());
				}
			}
		}
		for (var name : unclear) {
			warnings.add(name + " is no option because it has several default values");
			options.remove(name);
		}
		for (var option : options.values()) {
			String value = saved.get(option.name());
			boolean fits = value != null && (!option.toggle() || value.equals("true") || value.equals("false"));
			// Like in Iris a value may be missing in the list of the author, profiles do that
			if (fits && !value.equals(option.standard()) && Lexer.tokens(value).length > 0 && value.lines().count() == 1) {
				changed.put(option.name(), value);
			}
		}
	}

	/** In the order in which they stand in the pack */
	public Collection<Option> all() {
		return Collections.unmodifiableCollection(options.values());
	}

	/** Or null */
	public Option get(String name) {
		return options.get(name);
	}

	/** The value in use, null if there is no such option */
	public String value(String name) {
		String value = changed.get(name);
		if (value != null) {
			return value;
		}
		var option = options.get(name);
		return option == null ? null : option.standard();
	}

	/** Only the options that differ from what the author chose, this is what belongs into the settings file */
	public Map<String, String> changed() {
		return Map.copyOf(changed);
	}

	/** The options as shaders.properties sees them */
	void defineIn(Macros macros) {
		for (var option : options.values()) {
			String value = value(option.name());
			if (!option.toggle()) {
				macros.define(option.name(), value);
			} else if (value.equals("true")) {
				macros.define(option.name(), "1");
			}
		}
	}

	/** Writes the chosen values into a file. A file without any comes back as it is. */
	SourceFile apply(SourceFile file) {
		String[] result = null;
		for (var line : lines.getOrDefault(file.path(), List.of())) {
			var option = line.option;
			String value = changed.get(option.name());
			if (value == null) {
				continue;
			}
			if (result == null) {
				result = file.lines().clone();
			}
			String old = result[line.row];
			if (option.constant()) {
				int equals = old.indexOf('=');
				int start = old.indexOf(option.standard(), equals);
				result[line.row] = old.substring(0, start) + value + old.substring(start + option.standard().length());
			} else if (!option.toggle()) {
				result[line.row] = "#define " + option.name() + " " + value;
			} else if (value.equals("true")) {
				result[line.row] = FIRST_COMMENT.matcher(old).replaceFirst("");
			} else {
				result[line.row] = "//" + old;
			}
		}
		return result == null ? file : new SourceFile(file.path(), result);
	}

	private void scan(SourceFile file, Set<String> asked) {
		List<Line> found = null;
		for (int row = 0; row < file.lines().length; row++) {
			var words = new Words(file.lines()[row]);
			Option option = null;
			if (words.startsWith('c')) {
				option = words.take("const") ? constant(words) : null;
			} else if (words.startsWith('#')) {
				if (words.take("#ifdef") || words.take("#ifndef")) {
					String name = words.space() ? words.word() : null;
					words.space();
					if (name != null && words.atEnd()) {
						asked.add(name);
					}
				} else {
					option = define(words, false);
				}
			} else if (words.startsWith('/')) {
				option = words.comment() ? define(words, true) : null;
			}
			if (option != null) {
				if (found == null) {
					found = new ArrayList<>();
				}
				found.add(new Line(row, option));
			}
		}
		if (found != null) {
			lines.put(file.path(), found);
		}
	}

	private static Option constant(Words words) {
		if (!words.space()) {
			return null;
		}
		boolean toggle = words.take("bool");
		if (!toggle && !words.take("int") && !words.take("float") || !words.space()) {
			return null;
		}
		String name = words.word();
		words.space();
		if (name == null || !CONSTANTS.contains(name) || !words.take("=")) {
			return null;
		}
		words.space();
		String value = words.value();
		words.space();
		if (value == null || !words.take(";")) {
			return null;
		}
		words.space();
		String comment = words.comment() ? words.rest() : "";
		if (!toggle) {
			return choice(name, true, value, comment);
		}
		return value.equals("true") || value.equals("false") ? toggle(name, true, value, comment) : null;
	}

	private static Option define(Words words, boolean off) {
		words.space();
		if (!words.take("#define") || !words.space()) {
			return null;
		}
		String name = words.word();
		if (name == null) {
			return null;
		}
		boolean space = words.space();
		if (words.atEnd() || words.comment()) {
			return toggle(name, false, off ? "false" : "true", words.rest());
		}
		if (!space || off) {
			return null;
		}
		String value = words.value();
		words.space();
		return value != null && words.comment() ? choice(name, false, value, words.rest()) : null;
	}

	private static Option toggle(String name, boolean constant, String value, String comment) {
		return new Option(name, true, constant, value, List.of("false", "true"), comment.trim());
	}

	/** Without a list like [1 2 3] in the comment it is just a value. */
	private static Option choice(String name, boolean constant, String value, String comment) {
		int open = comment.indexOf('[');
		int close = comment.indexOf(']', open + 1);
		if (open < 0 || close < 0) {
			return null;
		}
		var values = new ArrayList<String>();
		for (String word : comment.substring(open + 1, close).trim().split("\\s+")) {
			values.add(word);
		}
		if (!values.contains(value)) {
			values.add(value);
		}
		return new Option(name, false, constant, value, List.copyOf(values),
				(comment.substring(0, open) + comment.substring(close + 1)).trim());
	}

	/** Reads a line from left to right */
	private static final class Words {
		private final String line;
		private int at;

		Words(String line) {
			this.line = line.trim();
		}

		boolean startsWith(char c) {
			return !line.isEmpty() && line.charAt(0) == c;
		}

		boolean atEnd() {
			return at == line.length();
		}

		boolean take(String text) {
			if (!line.startsWith(text, at)) {
				return false;
			}
			at += text.length();
			return true;
		}

		boolean space() {
			int start = at;
			while (!atEnd() && line.charAt(at) <= ' ') {
				at++;
			}
			return at > start;
		}

		boolean comment() {
			if (!line.startsWith("//", at)) {
				return false;
			}
			while (!atEnd() && line.charAt(at) == '/') {
				at++;
			}
			return true;
		}

		String word() {
			int start = at;
			while (!atEnd() && Lexer.isNamePart(line.charAt(at))) {
				at++;
			}
			return at == start ? null : line.substring(start, at);
		}

		/** A word or a number like -0.5 */
		String value() {
			int start = at;
			int end = at;
			while (end < line.length()
					&& (isDigit(end) || isDigit(end + 1) && ".-+".indexOf(line.charAt(end)) >= 0 || line.charAt(end) == '.')) {
				end++;
			}
			if (end < line.length() && end > start && (line.charAt(end) == 'f' || line.charAt(end) == 'F')) {
				end++;
			}
			boolean number = end > start && (end == line.length() || !Lexer.isNamePart(line.charAt(end)));
			if (!number) {
				return word();
			}
			at = end;
			return line.substring(start, end);
		}

		private boolean isDigit(int i) {
			return i < line.length() && Lexer.isDigit(line.charAt(i));
		}

		String rest() {
			return line.substring(at);
		}
	}
}
