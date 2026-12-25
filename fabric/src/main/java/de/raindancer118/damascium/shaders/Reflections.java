package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Finds where a pack puts a reflection over a color, "color = mix(color, reflection, part);", so that the player can make it stronger or
 * weaker. See docs/proof/horizon.md, 8.
 */
final class Reflections {
	private Reflections() {}

	/**
	 * @param part see {@link Inputs#scaleReflections}
	 * @return the same code if there is no reflection in it
	 */
	static List<Token> scaled(List<Token> code, String part) {
		int hole = part.indexOf("%s");
		var scaled = new ArrayList<Token>(code.size() + 16);
		int copied = 0;
		for (int i = 0; i + 1 < code.size(); i++) {
			if (!code.get(i).is("mix") || !code.get(i + 1).is("(")) {
				continue;
			}
			int close = Item.close(code, i + 1);
			var commas = commas(code, i + 1, close);
			if (commas.size() == 2 && isOverColor(code, i, commas.getFirst(), commas.getLast())) {
				scaled.addAll(code.subList(copied, commas.getLast() + 1));
				scaled.addAll(Lexer.list(" " + part.substring(0, hole)));
				scaled.addAll(code.subList(commas.getLast() + 1, close));
				scaled.addAll(Lexer.list(part.substring(hole + 2)));
				copied = close;
				i = close;
			}
		}
		if (copied == 0) {
			return code;
		}
		scaled.addAll(code.subList(copied, code.size()));
		return scaled;
	}

	/** @return where the commas are that separate the arguments between both brackets */
	private static List<Integer> commas(List<Token> code, int open, int close) {
		var commas = new ArrayList<Integer>();
		for (int i = open + 1; i < close; i++) {
			var token = code.get(i);
			if (token.is("(") || token.is("[")) {
				i = Item.close(code, i);
			} else if (token.is(",")) {
				commas.add(i);
			}
		}
		return commas;
	}

	/** @return whether the color that is written is the first argument, and only the second one is a reflection */
	private static boolean isOverColor(List<Token> code, int mix, int first, int second) {
		int base = mix + 2;
		int target = mix - 1 - (first - base);
		if (target < 0 || !code.get(mix - 1).is("=")) {
			return false;
		}
		for (int i = 0; i < first - base; i++) {
			if (!code.get(target + i).is(code.get(base + i).text())) {
				return false;
			}
		}
		return !isReflection(code.subList(base, first)) && isReflection(code.subList(first + 1, second));
	}

	private static boolean isReflection(List<Token> code) {
		return code.stream().anyMatch(token -> token.isName() && token.text().toLowerCase(Locale.ROOT).contains("reflect"));
	}
}
