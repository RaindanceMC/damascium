package de.raindancer118.damascium.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VertexPullingTest {
	private static String minecrafts(String name) throws IOException {
		try (var stream = VertexPullingTest.class.getResourceAsStream("/assets/minecraft/shaders/core/" + name + ".vsh")) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@ParameterizedTest
	@ValueSource(
			strings = {"rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull",
				"rendertype_entity_cutout_no_cull_z_offset", "rendertype_armor_cutout_no_cull", "rendertype_entity_smooth_cutout",
				"rendertype_entity_decal", "rendertype_entity_no_outline", "rendertype_eyes", "rendertype_energy_swirl",
				"rendertype_entity_translucent", "rendertype_entity_translucent_emissive", "rendertype_entity_alpha"})
	void everyEntityShaderOfMinecraftFetchesItsVertices(String name) throws IOException {
		var source = minecrafts(name);
		var text = VertexPulling.rewrite(source, false);
		assertNotNull(text);
		assertFalse(text.lines().anyMatch(line -> line.strip().startsWith("in ")), "still wants attributes");
		assertEquals(1, text.split("void main\\(\\)", -1).length - 1);
		assertTrue(text.contains("Position = damascium_place();"));
		assertTrue(text.startsWith("#version 430"));
		// Whatever it hands on and reads otherwise is still there
		source.lines().map(String::strip)
				.filter(line -> line.startsWith("out ") || line.startsWith("uniform ") || line.startsWith("#moj_import"))
				.forEach(line -> assertTrue(text.contains(line), line));
	}

	@Test
	void strangersAreLeftAlone() {
		assertNull(VertexPulling.rewrite("#version 150\nin vec2 Extra;\nvoid main() { gl_Position = Extra.xyxy; }", false),
				"unknown input");
		assertNull(VertexPulling.rewrite("#version 150\nin vec4 Position;\nvoid main() { gl_Position = Position; }", false),
				"another type");
		assertNull(VertexPulling.rewrite("#version 150\nlayout(location = 0) in vec3 Position;\nvoid main() {}", false),
				"a form it does not know");
		assertNull(VertexPulling.rewrite("#version 150\nin vec3 Position;", false), "nothing to run");
		assertNull(VertexPulling.rewrite("in vec3 Position;\nvoid main() {}", false), "no version");
	}

	@Test
	void onlyWhatIsReadIsSet() {
		var text = VertexPulling
				.rewrite("#version 150\nin vec3 Position;\nin vec2 UV1;\nvoid main() { gl_Position = vec4(Position, 1.0); }", true);
		assertTrue(text.contains("Position = damascium_place();"));
		assertFalse(text.contains("Normal = "));
		assertFalse(text.contains("UV1 = "));
		assertTrue(text.contains("fma(a, b, c)"));
	}

	@Test
	void functionsWithInParametersAreNoInputs() {
		assertNotNull(VertexPulling.rewrite("#version 150\nin vec3 Position;\nfloat twice(in float a) { return 2.0 * a; }\nvoid main() {}",
				false));
	}
}
