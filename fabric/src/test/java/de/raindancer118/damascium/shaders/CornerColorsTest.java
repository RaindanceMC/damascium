package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CornerColorsTest {
	private static Set<String> in(String code) {
		return CornerColors.in(Lexer.list(code));
	}

	@Test
	void findsWhatGetsTheColor() {
		assertEquals(Set.of("tint"), in("out vec4 tint; void main() { tint = gl_Color; }"));
		assertEquals(Set.of("tint"), in("void main() { gl_Position = ftransform(); tint.rgb = pow(gl_Color.rgb, vec3(2.2)); }"));
		assertEquals(Set.of("a", "b"), in("void main() { a = vec4(vaColor.rgb, 1.0); if (day) { b *= gl_Color; } }"));
	}

	@Test
	void leavesOutTheAlphaAndWhatIsNotHandedOn() {
		assertEquals(Set.of(), in("void main() { shade = gl_Color.a; }"));
		assertEquals(Set.of(), in("void main() { tint.a = gl_Color.a; }"));
		assertEquals(Set.of(), in("void main() { vec4 color = gl_Color; }"));
		assertEquals(Set.of(), in("void main() { if (gl_Color.r == gl_Color.g) discard; }"));
	}
}
