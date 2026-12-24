package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** How the files of a pack write down which texts and numbers they mean. */
final class Patterns {
	private static final int IGNORE_CASE = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
	/** Numbers below zero stand in brackets behind a minus. */
	private static final String NUMBER = "\\(?(-?\\d+)\\)?";
	private static final Pattern RANGE = Pattern.compile(NUMBER + "(?:-" + NUMBER + ")?");
	/** More than any pack has, so a slip of the pen does not fill the memory. */
	private static final int MOST_NUMBERS = 10000;

	private Patterns() {}

	/** @param wanted a text, or how to recognize it, like pattern:*let?er* or !regex:[0-9]+ */
	static Predicate<String> text(String wanted) {
		if (wanted.startsWith("!")) {
			return text(wanted.substring(1)).negate();
		}
		int colon = wanted.indexOf(':');
		var rest = wanted.substring(colon + 1);
		return switch (colon < 0 ? "" : wanted.substring(0, colon)) {
			case "pattern" -> wildcards(rest, 0);
			case "ipattern" -> wildcards(rest, IGNORE_CASE);
			case "regex" -> Pattern.compile(rest).asMatchPredicate();
			case "iregex" -> Pattern.compile(rest, IGNORE_CASE).asMatchPredicate();
			default -> wanted::equals;
		};
	}

	private static Predicate<String> wildcards(String text, int flags) {
		return Pattern.compile("\\Q" + text.replace("*", "\\E.*\\Q").replace("?", "\\E.\\Q") + "\\E", flags | Pattern.DOTALL)
				.asMatchPredicate();
	}

	/** @param text like 1-3 6 (-10)-15 */
	static DoublePredicate ranges(String text) {
		var ranges = new ArrayList<int[]>();
		for (var word : text.strip().split("[\\s,]+")) {
			var found = RANGE.matcher(word);
			if (!found.matches()) {
				throw new Broken("There is no range like " + word);
			}
			int from = Integer.parseInt(found.group(1));
			ranges.add(new int[] {from, found.group(2) == null ? from : Integer.parseInt(found.group(2))});
		}
		return value -> ranges.stream().anyMatch(range -> value >= range[0] && value <= range[1]);
	}

	/** @param text like 1-3 6, which gives 1, 2, 3 and 6 */
	static int[] numbers(String text) {
		var numbers = new ArrayList<Integer>();
		for (var word : text.split("[\\s,]+")) {
			var ends = word.split("-");
			int from = Integer.parseInt(ends[0]);
			int to = Integer.parseInt(ends[ends.length - 1]);
			for (int i = from; i <= to && numbers.size() < MOST_NUMBERS; i++) {
				numbers.add(i);
			}
		}
		return numbers.stream().mapToInt(i -> i).toArray();
	}
}
