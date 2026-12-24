package de.raindancer118.damascium.lod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;

class WaterShaderTest {
	private static final String WATER = """
			#version 330 core
			layout(location = 0) out vec4 iris_FragData0;
			uniform float far;
			in vec3 playerPos;
			void Shade(inout vec4 color) {
			color.rgb *= 0.5f;
			color = mix(color, vec4(fogColor, 0.0f), 0.5f);
			}
			void main() {
			vec4 color = vec4(1.0f);
			if (texture(depthtex0, gl_FragCoord.xy).r < 1.0f) discard;
			if (gl_FragCoord.x < 1.0f) discard;
			color.a = 0.98f;
			float lengthCylinder = max(length(playerPos.xz), abs(playerPos.y) * 2.0f);
			color.a *= smoothstep(far * 0.4f, far * 0.6f, lengthCylinder);
			Shade(color);
			float prevAlpha = color.a;
			color.a = prevAlpha * (1.0f - sky);
			iris_FragData0 = color;
			}
			""";

	@Test
	void stopsBeforeShadingWhereWaterIsInvisible() {
		var text = WaterShader.skipInvisible(WATER);
		int stop = text.indexOf(
				"if (max(length(playerPos.xz), abs(playerPos.y) * 2.0f) <= far * 0.4f) {\niris_FragData0 = vec4(0.0f);\nreturn;\n}\n");
		assertTrue(stop > text.lastIndexOf("discard;"), "discarded pixels write no depth, so they still have to be discarded first");
		assertTrue(stop < text.indexOf("color.a = 0.98f;"));
	}

	@Test
	void leavesShadersAloneWhoseAlphaMayStillGrow() {
		for (var statement : new String[] {"color.a = 1.0f;\n", "color.a += 0.1f;\n", "color = mix(color, vec4(1.0f), 0.5f);\n",
			"discard;\n", "color.rgba += 1.0f;\n"}) {
			var text = WATER.replace("Shade(color);\nfloat", "Shade(color);\n" + statement + "float");
			assertEquals(text, WaterShader.skipInvisible(text), statement);
			var inFunction = WATER.replace("color.rgb *= 0.5f;\n", statement);
			assertEquals(inFunction, WaterShader.skipInvisible(inFunction), statement);
		}
	}

	@Test
	void knowsWhichBlendingHidesZeroAlpha() {
		assertTrue(WaterShader.zeroAlphaVanishes(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA));
		assertFalse(WaterShader.zeroAlphaVanishes(GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE),
				"adds its colour whatever alpha is");
		assertFalse(WaterShader.zeroAlphaVanishes(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ZERO), "clears alpha");
	}

	@Test
	void leavesShadersAloneThatWriteMoreThanColour() {
		for (var text : new String[] {
			WATER.replace("uniform float far;", "layout(location = 1) out vec4 iris_FragData1;\nuniform float far;"),
			WATER.replace("Shade(color);\nfloat", "gl_FragDepth = 0.5f;\nfloat"),
			WATER.replace("iris_FragData0 = color;", "iris_FragData0 = vec4(color.rgb, 1.0f);"),
			WATER.replace("smoothstep(far * 0.4f, far * 0.6f", "smoothstep(far * 0.6f, far * 0.4f"),
			WATER.replace("in vec3 playerPos;", "vec3 playerPos = vec3(0.0f);"),
			"",
		}) {
			assertEquals(text, WaterShader.skipInvisible(text));
		}
	}
}
