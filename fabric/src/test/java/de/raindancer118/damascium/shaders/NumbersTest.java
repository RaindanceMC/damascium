package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class NumbersTest {
	@Test
	void numbersWithAPointGetAnEnding() {
		assertEquals("clamp(a, 0.0f, 1)", Numbers.withEndings("clamp(a, 0.0, 1)"));
		assertEquals("1.f + .5f - 1e3f * 2.5e-3f / 1.5E+2f;", Numbers.withEndings("1. + .5 - 1e3 * 2.5e-3 / 1.5E+2;"));
		assertEquals("vec2(1.0f,2.0f).x*3.0f", Numbers.withEndings("vec2(1.0,2.0).x*3.0"));
	}

	@Test
	void everythingElseStays() {
		String others = """
				#version 430 core
				uint a1 = 0x1e5u + 1u; int b = 10; float c = 1.0f + 2.F; double d = 1.0lf;
				vec3 e2 = f1.xyz * g[1].x; x.y1e2 = colortex1e3;""";
		assertEquals(others, Numbers.withEndings(others));
	}
}
