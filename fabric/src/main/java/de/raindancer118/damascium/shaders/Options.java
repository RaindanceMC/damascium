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

/**
 * The options in the sources of a pack, and the values that the player chose for them. An option is a line like "#define SHADOWS", "#define
 * SAMPLES 4 // [2 4 8]" or "const float sunPathRotation = -40.0; // [-40.0 0.0]". {@link #apply} writes the chosen value into it.
 */
public final class Options {
	/** Only these may be changed when they are a "const", everything else could be needed as it is. */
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

	/** An option at one place in a file. */
	private record Line(int row, Option option) {}

	/** By file. */
	private final Map<String, List<Line>> lines = new HashMap<>();
	private final Map<String, Option> options = new LinkedHashMap<>();
	private final Map<String, String> changed = new HashMap<>();

	/** @param saved the values from the settings file of the pack, unknown names are ignored */
	Options(Collection<SourceFile> files, Map<String, String> saved, Warnings warnings) {
		var asked = new HashSet<String>();
		for (var file : files) {
			scan(file, asked);
		}
		collect(files, asked, warnings);
		change(saved);
	}

	/** Takes other values for some options and keeps the rest. Files that {@link #apply} already went through do not change by that. */
	public void change(Map<String, String> values) {
		values.forEach((name, value) -> {
			var option = options.get(name);
			if (option == null || !fits(value, option)) {
				return;
			}
			if (value.equals(option.standard())) {
				changed.remove(name);
			} else {
				changed.put(name, value);
			}
		});
	}

	/** Puts together what several files say about the same option. */
	private void collect(Collection<SourceFile> files, Set<String> asked, Warnings warnings) {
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
	}

	/** Like in Iris a value may be missing in the list of the author, profiles do that. It only has to stay a value. */
	private static boolean fits(String value, Option option) {
		if (option.toggle()) {
			return value.equals("true") || value.equals("false");
		}
		return Lexer.tokens(value).length > 0 && value.lines().count() == 1;
	}

	/** In the order in which they stand in the pack. */
	public Collection<Option> all() {
		return Collections.unmodifiableCollection(options.values());
	}

	/** Or null. */
	public Option get(String name) {
		return options.get(name);
	}

	/** The value in use, null if there is no such option. */
	public String value(String name) {
		String value = changed.get(name);
		if (value != null) {
			return value;
		}
		var option = options.get(name);
		return option == null ? null : option.standard();
	}

	/** Only the options that differ from what the author chose, this is what belongs into the settings file. */
	public Map<String, String> changed() {
		return Map.copyOf(changed);
	}

	/** The options as shaders.properties sees them. */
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

	/**
	 * Writes the chosen values into a file. A file without any comes back as it is.
	 * @param live options that get the name of their uniform instead
	 */
	SourceFile apply(SourceFile file, LiveOptions live) {
		String[] result = null;
		for (var line : lines.getOrDefault(file.path(), List.of())) {
			String uniform = live.uniform(line.option.name());
			String value = uniform == null ? changed.get(line.option.name()) : uniform;
			if (value != null) {
				result = result == null ? file.lines().clone() : result;
				result[line.row] = applied(result[line.row], line.option, value);
			}
		}
		return result == null ? file : new SourceFile(file.path(), result);
	}

	private static String applied(String line, Option option, String value) {
		if (option.constant()) {
			int start = line.indexOf(option.standard(), line.indexOf('='));
			return line.substring(0, start) + value + line.substring(start + option.standard().length());
		}
		if (!option.toggle()) {
			return "#define " + option.name() + " " + value;
		}
		return value.equals("true") ? FIRST_COMMENT.matcher(line).replaceFirst("") : "//" + line;
	}

	/** @param asked gets the names that an #ifdef or #ifndef looks at. A switch that nobody asks for is no option. */
	private void scan(SourceFile file, Set<String> asked) {
		var found = new ArrayList<Line>();
		for (int row = 0; row < file.lines().length; row++) {
			var words = new Words(file.lines()[row]);
			Option option = null;
			if (words.startsWith('c')) {
				option = words.take("const") ? constant(words) : null;
			} else if (words.startsWith('/')) {
				option = words.takeSlashes() ? define(words, true) : null;
			} else if (words.startsWith('#')) {
				if (words.take("#ifdef") || words.take("#ifndef")) {
					String name = words.takeSpace() ? words.takeName() : null;
					words.takeSpace();
					if (name != null && words.atEnd()) {
						asked.add(name);
					}
				} else {
					option = define(words, false);
				}
			}
			if (option != null) {
				found.add(new Line(row, option));
			}
		}
		if (!found.isEmpty()) {
			lines.put(file.path(), found);
		}
	}

	/** Behind the "const". */
	private static Option constant(Words words) {
		if (!words.takeSpace()) {
			return null;
		}
		boolean toggle = words.take("bool");
		if (!toggle && !words.take("int") && !words.take("float") || !words.takeSpace()) {
			return null;
		}
		String name = words.takeName();
		words.takeSpace();
		if (name == null || !CONSTANTS.contains(name) || !words.take("=")) {
			return null;
		}
		words.takeSpace();
		String value = words.takeValue();
		words.takeSpace();
		if (value == null || !words.take(";")) {
			return null;
		}
		words.takeSpace();
		String comment = words.takeSlashes() ? words.rest() : "";
		if (!toggle) {
			return choice(name, true, value, comment);
		}
		return value.equals("true") || value.equals("false") ? toggle(name, true, value, comment) : null;
	}

	/** @param off whether the line is a comment, then only a switch can be meant */
	private static Option define(Words words, boolean off) {
		words.takeSpace();
		if (!words.take("#define") || !words.takeSpace()) {
			return null;
		}
		String name = words.takeName();
		if (name == null) {
			return null;
		}
		boolean space = words.takeSpace();
		if (words.atEnd() || words.takeSlashes()) {
			return toggle(name, false, off ? "false" : "true", words.rest());
		}
		if (!space || off) {
			return null;
		}
		String value = words.takeValue();
		words.takeSpace();
		return value != null && words.takeSlashes() ? choice(name, false, value, words.rest()) : null;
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

	/** Reads a line from left to right. Whatever is not there is not taken. */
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

		boolean takeSpace() {
			int start = at;
			while (!atEnd() && line.charAt(at) <= ' ') {
				at++;
			}
			return at > start;
		}

		/** The beginning of a comment. */
		boolean takeSlashes() {
			if (!line.startsWith("//", at)) {
				return false;
			}
			while (!atEnd() && line.charAt(at) == '/') {
				at++;
			}
			return true;
		}

		/** Or null. */
		String takeName() {
			int start = at;
			while (!atEnd() && Lexer.isNamePart(line.charAt(at))) {
				at++;
			}
			return at == start ? null : line.substring(start, at);
		}

		/** A name or a number like -0.5, or null. */
		String takeValue() {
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
				return takeName();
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
