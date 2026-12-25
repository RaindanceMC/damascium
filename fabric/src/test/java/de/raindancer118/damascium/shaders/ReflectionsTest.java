package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class ReflectionsTest {
	private static String scaled(String code) {
		return Token.print(Reflections.scaled(Lexer.list(code), "more(%s, at)"));
	}

	private static void staysAsItIs(String code) {
		var tokens = Lexer.list(code);
		assertSame(tokens, Reflections.scaled(tokens, "more(%s, at)"), code);
	}

	@Test
	void aReflectionOverAColorIsScaled() {
		assertEquals("color.rgb = mix(color.rgb, reflection.rgb,more( fresnelM, at));",
				scaled("color.rgb = mix(color.rgb, reflection.rgb, fresnelM);"));
		assertEquals("if (wet) a[i] = mix(a[i], max(skyReflect(n, 1.0), vec3(0)),more( f(x, y) * 0.5, at)); b = 1;",
				scaled("if (wet) a[i] = mix(a[i], max(skyReflect(n, 1.0), vec3(0)), f(x, y) * 0.5); b = 1;"));
	}

	@Test
	void severalOfThemAreScaled() {
		assertEquals("c = mix(c, reflectA,more( x, at)); c = mix(c, d, 0.5); c = mix(c, reflectB,more( y, at));",
				scaled("c = mix(c, reflectA, x); c = mix(c, d, 0.5); c = mix(c, reflectB, y);"));
	}

	/** What the reflection itself is made of has to stay. */
	@Test
	void everythingElseStays() {
		staysAsItIs("color = mix(color, fogColor, fog);");
		staysAsItIs("skyReflection = mix(color * 0.5, skyReflection, skyLightFactor);");
		staysAsItIs("reflection = mix(reflection, reflectionOfClouds, clouds.a);");
		staysAsItIs("vec3 result = mix(color, reflection, 0.5);");
		staysAsItIs("mix(color, reflection, part);");
		staysAsItIs("color = mix(color, reflection);");
		staysAsItIs("color = mix(");
		staysAsItIs("mix");
	}
}
