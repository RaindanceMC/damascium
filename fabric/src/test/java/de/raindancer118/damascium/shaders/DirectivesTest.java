package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DirectivesTest {
	private final Warnings warnings = new Warnings();
	private final Directives directives = new Directives();

	private static List<Token> tokens(String source) {
		return List.of(Lexer.tokens(source));
	}

	private void read(String source) {
		directives.accept(Directives.constants(tokens(source)), warnings, "final");
	}

	private int[] drawBuffers(String source) {
		return Directives.drawBuffers(tokens(source), warnings, "final");
	}

	@Test
	void readsConstantsInAndOutsideOfComments() {
		read("""
				/*
				const int colortex0Format = RGBA16F;
				const int gaux4Format = R11F_G11F_B10F; // the sky
				const bool colortex3Clear = false;
				const vec4 colortex4ClearColor = vec4(0.5, 1.0, 0.0, 1.0);
				*/
				const int shadowMapResolution = 2048;
				const float shadowDistance = 128.0f;
				const float sunPathRotation = -40.0;
				const bool shadowHardwareFiltering1 = true;
				const bool shadowcolor0Nearest = true;
				const int samples = 4 * 2;
				""");
		assertEquals(TextureFormat.RGBA16F, directives.colors[0].format);
		assertEquals(TextureFormat.R11F_G11F_B10F, directives.colors[7].format);
		assertFalse(directives.colors[3].clear);
		assertArrayEquals(new float[] {0.5F, 1, 0, 1}, directives.colors[4].clearColor);
		assertNull(directives.colors[0].clearColor);
		assertEquals(2048, directives.shadowResolution);
		assertEquals(128, directives.shadowDistance);
		assertEquals(-40, directives.sunPathRotation);
		assertFalse(directives.shadowDepths[0].compare);
		assertTrue(directives.shadowDepths[1].compare);
		assertTrue(directives.shadowColors[0].nearest);
		assertEquals(List.of(), warnings.all());
	}

	@Test
	void theLastValueCounts() {
		read("const int shadowMapResolution = 512;\nconst int shadowMapResolution = 1024;\n");
		assertEquals(1024, directives.shadowResolution);
	}

	@Test
	void complainsAboutBrokenValues() {
		read("const int colortex0Format = RGB99;\nconst int shadowMapResolution = big;\nconst vec4 colortex1ClearColor = vec4(1.0);\n");
		assertEquals(TextureFormat.RGBA, directives.colors[0].format);
		assertEquals(3, warnings.all().size());
	}

	@Test
	void findsTheBuffersThatAProgramWrites() {
		assertArrayEquals(new int[] {0}, drawBuffers("void main() {}"));
		assertArrayEquals(new int[] {0, 6, 3}, drawBuffers("/* DRAWBUFFERS:063 */ void main() {}"));
		assertArrayEquals(new int[] {0, 12, 3}, drawBuffers("/* RENDERTARGETS: 0,12, 3 */"));
		assertArrayEquals(new int[] {1}, drawBuffers("/* DRAWBUFFERS:063 */\n/* DRAWBUFFERS:1 */"));
		assertArrayEquals(new int[] {0}, drawBuffers("// DRAWBUFFERS:063"));
		assertArrayEquals(new int[] {0}, drawBuffers("/* RENDERTARGETS: 0,99 */"));
		assertEquals(1, warnings.all().size());
	}

	@Test
	void findsMipmaps() {
		var constants = Directives.constants(tokens("""
				const bool colortex5MipmapEnabled = true;
				const bool gdepthMipmapEnabled = true;
				const bool colortex1MipmapEnabled = false;
				const bool colortex9MipmapEnabled = true;
				const bool myMipmapEnabled = true;
				"""));
		assertArrayEquals(new int[] {5, 9}, Directives.mipmaps(constants));
	}
}
