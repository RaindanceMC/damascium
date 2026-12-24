package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShaderTest {
	private static Shader shader(String vertex, String fragment) {
		var shader = new Shader();
		shader.sources.put(Stage.VERTEX, vertex);
		shader.sources.put(Stage.FRAGMENT, fragment);
		shader.add(new Shader.Uniform("sampler2D", "colortex0", 1, ""));
		return shader;
	}

	@Test
	void numbersBecomeConstantsInEveryStage() {
		var before = shader("uniform float rain;\nvoid main() {}",
				"uniform highp float rain;\nuniform  int  water ;\nuniform bool roof;\nuniform float rainy;\nvoid main() { float a = rain; }");
		var after = before.withConstants(Map.of("rain", 1.7777778F, "water", 2F, "roof", 1F));
		assertEquals("const float rain = 1.7777778;\nvoid main() {}", after.sources.get(Stage.VERTEX));
		assertEquals(
				"const float rain = 1.7777778;\nconst int water = 2;\nconst bool roof = true;\nuniform float rainy;\nvoid main() { float a = rain; }",
				after.sources.get(Stage.FRAGMENT));
		assertEquals(before.samplers, after.samplers);
		assertNotEquals(before.hash(), after.hash());
	}

	/** Exactly the number that the uniform had. */
	@Test
	void noNumberIsRounded() {
		for (float number : new float[] {0, -0F, 0.05F, 1F / 3, Float.MIN_VALUE, Float.MAX_VALUE, -12.5F, 1E10F}) {
			var source = shader("", "uniform float x;").withConstants(Map.of("x", number)).sources.get(Stage.FRAGMENT);
			assertEquals(Float.floatToIntBits(number),
					Float.floatToIntBits(Float.parseFloat(source.substring("const float x = ".length(), source.length() - 1))));
		}
	}

	@Test
	void onlySimpleNumbers() {
		var shader = shader("uniform vec3 x;", "uniform float y[2]; uniform sampler2D z;");
		assertNull(shader.withConstants(Map.of("x", 1F, "y", 1F, "z", 1F)));
		for (float number : List.of(Float.NaN, Float.POSITIVE_INFINITY)) {
			assertNull(shader("", "uniform float x;").withConstants(Map.of("x", number)));
		}
		assertNull(shader("", "uniform float x;").withConstants(Map.of()));
	}
}
