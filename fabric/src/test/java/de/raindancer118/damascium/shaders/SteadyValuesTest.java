package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SteadyValuesTest {
	private static final String UNIFORMS = "#version 330 compatibility\nuniform mat4 gbufferModelView; uniform float timeAngle; ";

	@TempDir
	Path folder;
	private String corners;
	private String pixels;

	private void translate(Inputs inputs, String vertex, String fragment) throws Exception {
		var warnings = new Warnings();
		var sources = new Preprocessor.Result[Stage.values().length];
		sources[Stage.VERTEX.ordinal()] = Preprocessor.glsl(Unit.glsl(SourceFile.of("test.vsh", vertex), warnings), null, new Macros(),
				warnings);
		sources[Stage.FRAGMENT.ordinal()] = Preprocessor.glsl(Unit.glsl(SourceFile.of("test.fsh", fragment), warnings), null, new Macros(),
				warnings);
		var shader = Translator.translate("test", sources, inputs, AlphaTest.OFF, warnings);
		if (Files.isExecutable(Glslang.PATH)) {
			assertNull(Glslang.check(folder, shader), () -> shader.sources.toString());
		}
		corners = shader.sources.get(Stage.VERTEX).replaceAll("\\s+", " ");
		pixels = shader.sources.get(Stage.FRAGMENT).replaceAll("\\s+", " ");
	}

	private static Inputs manyCorners() {
		return Inputs.game(EnumSet.allOf(Inputs.Attribute.class)).manyCorners();
	}

	/** @param main what the vertex shader does to find "value" */
	private void value(String declarations, String main) throws Exception {
		translate(manyCorners(),
				UNIFORMS + "flat out vec3 value; " + declarations + " void main() { gl_Position = ftransform(); " + main + " }",
				"#version 330 compatibility\nflat in vec3 value; void main() { gl_FragData[0] = vec4(value, 1.0); }");
	}

	private void assertMoved(String value) {
		assertFalse(corners.contains("out vec3 value"), corners);
		assertFalse(pixels.contains("in vec3 value"), pixels);
		assertTrue(pixels.contains("vec3 value = " + value + ";"), pixels);
	}

	private void assertStays() {
		assertTrue(corners.contains("flat out vec3 value"), corners);
		assertTrue(pixels.contains("flat in vec3 value"), pixels);
	}

	@Test
	void whatOnlyNeedsUniformsMoves() throws Exception {
		value("", "value = normalize(gbufferModelView[1].xyz);");
		assertMoved("normalize(gbufferModelView[1].xyz)");
		assertTrue(pixels.contains("uniform mat4 gbufferModelView;"), pixels);
		assertFalse(corners.contains("uniform mat4 gbufferModelView;") && !corners.contains("value ="), corners);
	}

	/** With parameters that write, a name alone in brackets could be one of those. A uniform never is. */
	@Test
	void aUniformStaysWhatItIs() throws Exception {
		String change = "void change(inout vec3 it) { it += 1.0; } ";
		value(change, "vec3 other = mat3(gbufferModelView) * vec3(1.0); change(other); value = mat3(gbufferModelView)[1];");
		assertMoved("mat3(gbufferModelView)[1]");
		value(change, "vec3 timeAngle = vec3(1.0); change(timeAngle); value = timeAngle;");
		assertStays();
	}

	@Test
	void functionsAndConstantsComeAlong() throws Exception {
		value("const float TILT = 0.5; const vec2 TILTED = vec2(cos(TILT), -sin(TILT)); float day = timeAngle * 2.0; float turned(float a) "
				+ "{ return fract(a + TILT); } vec3 sun() { float angle = turned(day); if (angle > 0.5) { angle -= 0.5; } "
				+ "return normalize((gbufferModelView * vec4(-sin(angle), cos(angle) * TILTED, 1.0)).xyz); }", "value = sun();");
		assertMoved("ofCornersun()");
		assertTrue(pixels.contains("const float ofCornerTILT = 0.5;"), pixels);
		assertTrue(pixels.contains("float ofCornerday = timeAngle * 2.0;"), pixels);
		assertTrue(pixels.contains("return fract(a + ofCornerTILT);"), pixels);
	}

	@Test
	void whatMainFindsOnTheWayComesAlong() throws Exception {
		value("vec3 up;", "up = gbufferModelView[1].xyz; float strength = timeAngle * 0.5; value = up * strength;");
		assertMoved("ofCornerup * ofCornerstrength");
	}

	/** The fragment shader may mean something else by the same name. */
	@Test
	void namesDoNotCollide() throws Exception {
		translate(manyCorners(), UNIFORMS + "flat out vec3 value; const float A = 1.0; vec3 sun() { return vec3(A, timeAngle, 0.0); } "
				+ "void main() { gl_Position = ftransform(); value = sun(); }",
				"#version 330 compatibility\nconst float A = 2.0; float sun() { return A; } uniform float timeAngle; flat in vec3 value; "
						+ "void main() { gl_FragData[0] = vec4(value, sun() + timeAngle); }");
		assertMoved("ofCornersun()");
		assertTrue(pixels.contains("float sun() { return A; }"), pixels);
		assertEquals(pixels.indexOf("uniform float timeAngle;"), pixels.lastIndexOf("uniform float timeAngle;"), pixels);
	}

	@Test
	void aUniformThatIsSomethingElseThereStopsIt() throws Exception {
		translate(manyCorners(), UNIFORMS + "flat out vec3 value; void main() { gl_Position = ftransform(); value = vec3(timeAngle); }",
				"#version 330 compatibility\nconst float timeAngle = 2.0; flat in vec3 value; "
						+ "void main() { gl_FragData[0] = vec4(value, timeAngle); }");
		assertStays();
	}

	@ParameterizedTest
	@ValueSource(
			strings = {
				"value = gl_NormalMatrix * gl_Normal;",
				"value = gl_Color.rgb * timeAngle;",
				"value = vec3(float(gl_VertexID));",
				"value = vec3(mc_Entity.x);",
				"value = texture2D(noisetex, vec2(timeAngle)).rgb;",
				"value = vec3(timeAngle); if (gl_Color.r > 0.5) { value = vec3(1.0); }",
				"value = vec3(timeAngle); value.x += 1.0;",
				"value = vec3(timeAngle); value.yz *= 2.0;",
				"value = vec3(timeAngle); change(value);",
				"if (gl_Color.r > 0.5) value = vec3(timeAngle);",
				"if (gl_Color.r > 0.5) { value = vec3(timeAngle); } else { value = vec3(0.0); }",
				"float a = gl_Color.r; value = vec3(a);",
				"float a = timeAngle; a += gl_Color.r; value = vec3(a);",
				"value = vec3(later); later = timeAngle;",
				"value = summed();",
				"value = vec3(ofMain()); later = timeAngle;"})
	void everythingElseStays(String main) throws Exception {
		value("in vec4 mc_Entity; uniform sampler2D noisetex; float later; void change(inout vec3 it) { it += 1.0; } "
				+ "float ofMain() { return later; } vec3 summed() { vec3 sum = vec3(0.0); for (int i = 0; i < 9; i++) { sum += timeAngle; } "
				+ "return sum; }", main);
		assertStays();
	}

	@Test
	void blendedOnesStay() throws Exception {
		translate(manyCorners(), UNIFORMS + "out vec3 value; void main() { gl_Position = ftransform(); value = vec3(timeAngle); }",
				"#version 330 compatibility\nin vec3 value; void main() { gl_FragData[0] = vec4(value, 1.0); }");
		assertTrue(corners.contains("out vec3 value"), corners);
	}

	/** Four corners for the whole screen are cheaper than all of its pixels. */
	@Test
	void fewCornersKeepTheirs() throws Exception {
		translate(Inputs.game(EnumSet.allOf(Inputs.Attribute.class)),
				UNIFORMS + "flat out vec3 value; void main() { gl_Position = ftransform(); value = vec3(timeAngle); }",
				"#version 330 compatibility\nflat in vec3 value; void main() { gl_FragData[0] = vec4(value, 1.0); }");
		assertStays();
	}
}
