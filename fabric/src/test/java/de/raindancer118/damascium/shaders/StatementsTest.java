package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class StatementsTest {
	private static final Token[] DARK = Lexer.tokens("shadowMult = vec3(0.0);");

	private static String without(String code) {
		return Token.print(Statements.without(Lexer.list(code), DARK));
	}

	@Test
	void theStatementIsLeftOut() {
		assertEquals("vec3 shadowMult = vec3(1.0);; light(shadowMult);",
				without("vec3 shadowMult = vec3(1.0); shadowMult = vec3( 0.0 ); light(shadowMult);"));
	}

	/** Something has to stay for them to decide about. */
	@Test
	void conditionsKeepTheirMeaning() {
		assertEquals("if (far); else; b = 1;", without("if (far) shadowMult = vec3(0.0); else shadowMult = vec3(0.0); b = 1;"));
	}

	@Test
	void everythingElseStays() {
		for (String code : new String[] {"vec3 shadowMult = vec3(0.0);", "light.shadowMult = vec3(0.0);", "shadowMult = vec3(0.5);",
			"shadowMult = vec3(0.0", "a = shadowMult = vec3(0.0);", ""}) {
			var tokens = Lexer.list(code);
			assertSame(tokens, Statements.without(tokens, DARK), code);
		}
	}
}
