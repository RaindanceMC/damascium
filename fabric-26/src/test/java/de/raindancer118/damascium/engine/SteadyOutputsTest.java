package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SteadyOutputsTest {
	@Test
	void onlyThePositionIsInvariant() {
		var steady = SteadyOutputs
				.of("#version 330\ninvariant gl_Position;\ninvariant out vec2 place;\nout vec4 color;\ninvariant color;\n");
		assertTrue(steady.startsWith("#version 330\n#ifdef GL_ARB_gpu_shader5\n"), steady);
		assertEquals("\ninvariant gl_Position;\ndamascium_steady out vec2 place;\nout vec4 color;\ndamascium_steady color;\n",
				steady.substring(steady.indexOf("#endif") + 6));
	}

	@Test
	void othersStayAsTheyAre() {
		var shader = "#version 330\ninvariant gl_Position;\nout vec4 color;\n";
		assertSame(shader, SteadyOutputs.of(shader));
	}
}
