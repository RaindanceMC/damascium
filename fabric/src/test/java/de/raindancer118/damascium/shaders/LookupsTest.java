package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class LookupsTest {
	private static String limited(String code) {
		return Token.print(Lookups.atMost(Lexer.list(code), "behind", "0.9")).replace(" ", "");
	}

	@Test
	void whatIsReadIsNotMore() {
		assertEquals("floatd=min(texture2D(behind,uv.xy),0.9).x;", limited("float d = texture2D(behind, uv.xy).x;"));
		assertEquals("a(min(texelFetch(behind,ivec2(at(1)),0),0.9).r,min(texture(behind,b),0.9));",
				limited("a(texelFetch(behind, ivec2(at(1)), 0).r, texture(behind, b));"));
	}

	@Test
	void everythingElseStays() {
		for (String code : new String[] {"uniform sampler2D behind;", "float d = texture2D(front, uv).x;", "float d = linear(behind, uv);",
			"float d = linear(behind);", "behind", ""}) {
			var tokens = Lexer.list(code);
			assertSame(tokens, Lookups.atMost(tokens, "behind", "0.9"), code);
		}
	}
}
