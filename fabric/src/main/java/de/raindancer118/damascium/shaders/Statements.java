package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;

/** Takes single statements out of the code of a pack that only make sense together with others which are missing. */
final class Statements {
	private Statements() {}

	/**
	 * @param statement with its semicolon, which is all that stays of it
	 * @return the same code if it is not in there
	 */
	static List<Token> without(List<Token> code, Token[] statement) {
		List<Token> rest = code;
		int removed = 0;
		for (int i = 0; i + statement.length <= code.size(); i++) {
			if (!isAt(code, i, statement)) {
				continue;
			}
			if (rest == code) {
				rest = new ArrayList<>(code);
			}
			int from = i - removed;
			rest.subList(from, from + statement.length - 1).clear();
			removed += statement.length - 1;
			i += statement.length - 1;
		}
		return rest;
	}

	private static boolean isAt(List<Token> code, int at, Token[] statement) {
		for (int i = 0; i < statement.length; i++) {
			if (!code.get(at + i).is(statement[i].text())) {
				return false;
			}
		}
		if (at == 0) {
			return true;
		}
		var before = code.get(at - 1);
		return before.is(";") || before.is("{") || before.is("}") || before.is(")") || before.is("else");
	}
}
