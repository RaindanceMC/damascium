package de.raindancer118.damascium.shaders;

import java.util.List;

/**
 * Lets the player change how far the haze of a pack reaches while the game runs. Packs keep that as a number with a name like
 * ATM_FOG_DISTANCE, and calculate with it wherever they need it. See docs/proof/horizon.md, 8.
 */
public final class Haze {
	/** The uniform that says how many times as far as the pack wants. */
	public static final String REACH = "damascium_HazeReach";

	/** The uniform that says after how many blocks it starts, below 0 for where the pack wants it. */
	public static final String START = "damascium_HazeStart";

	private static final String DISTANCE = "FOG_DISTANCE";
	/** A smaller number behind a minus is hardly a distance in blocks. */
	private static final float LEAST_START = 8;
	private static final List<Token> OR_START = Lexer.list(" : " + START + ")");
	private static final List<Token> TIMES_REACH = Lexer.list(" * " + REACH + ")");

	private Haze() {}

	/** @return whether the macro is such a number */
	static boolean isDistance(Macro macro) {
		return macro.name.endsWith(DISTANCE) && macro.parameters == null && macro.body.length == 1 && macro.body[0].kind() == Token.NUMBER;
	}

	/**
	 * What a "const" holds has to be known before the shader runs, and where nothing is calculated the number may be the size of something.
	 *
	 * @param before all code in front of the number
	 * @return whether it is multiplied or divided by in a calculation that may use a uniform
	 */
	static boolean isFactor(List<Token> before) {
		if (before.isEmpty() || !before.getLast().is("*") && !before.getLast().is("/")) {
			return false;
		}
		for (int i = before.size() - 1; i >= 0; i--) {
			var token = before.get(i);
			if (token.is("const")) {
				return false;
			}
			if (token.is(";") || token.is("{") || token.is("}")) {
				break;
			}
		}
		return true;
	}

	/** Finds the number in something like "max(distance - 40.0, 0.0)" that belongs to the same calculation, and lets the player choose. */
	static void moveStart(List<Token> before) {
		for (int i = before.size() - 1; i >= 2; i--) {
			var token = before.get(i);
			if (token.is(";") || token.is("{") || token.is("}")) {
				return;
			}
			if (token.kind() == Token.NUMBER && before.get(i - 1).is("-") && before.get(i - 2).isName() && isDistance(token)) {
				before.addAll(i + 1, OR_START);
				before.addAll(i, Lexer.list(" (" + START + " < 0.0 ?"));
				return;
			}
		}
	}

	private static boolean isDistance(Token number) {
		try {
			return Float.parseFloat(number.text()) >= LEAST_START;
		} catch (NumberFormatException other) {
			return false;
		}
	}

	static Token[] scaled(Token number) {
		var tokens = new Token[TIMES_REACH.size() + 2];
		tokens[0] = new Token(Token.SYMBOL, "(", number.gap());
		tokens[1] = number.behind(Token.NONE);
		for (int i = 0; i < TIMES_REACH.size(); i++) {
			tokens[i + 2] = TIMES_REACH.get(i);
		}
		return tokens;
	}
}
