package de.raindancer118.damascium.lod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ShaderSplitTest {
	private final String vertex = read("/lod.vsh");
	private final String fragment = read("/lod.fsh");

	private static String read(String name) {
		try (var in = ShaderSplitTest.class.getResourceAsStream(name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	@Test
	void lightsFromTheGeometryBufferInsteadOfVaryings() {
		var split = ShaderSplit.of(vertex, fragment).orElseThrow();
		assertEquals(0.4f, split.hiddenUntil(), 1e-6f);
		assertEquals(0.6f, split.solidFrom(), 1e-6f);
		for (var name : new String[] {"normal", "playerPos", "glColor", "lmCoord", "mat"}) {
			assertFalse(split.lightFragment().matches("(?s).*\\bin \\w+ " + name + ";.*"), name);
		}
		assertTrue(split.lightFragment().contains("flat in vec3 upVec, sunVec;"), "the same for every pixel, so still a varying");
		assertFalse(split.lightFragment().contains("gl_FragCoord.z"));
	}

	@Test
	void fadesNearSectionsWithThePacksOwnCode() {
		var near = ShaderSplit.of(vertex, fragment).orElseThrow().fadingFragment();
		assertTrue(near.contains("if (color.a < 0.5f) discard;\nuvec4 damasciumColor"), "records right after the pack has decided");
		assertFalse(near.contains("color.rgb *= NdotU"), "no lighting");
		assertTrue(near.contains("out uvec4 damascium_record;"));
		assertFalse(near.contains("out vec4 iris_FragData0"));
		assertFalse(ShaderSplit.of(vertex, fragment).orElseThrow().lightFragment().contains("(color.a < 0.5f) discard"), "decided already");
	}

	@Test
	void doesNotSplitWhatDiscardsInsideABlock() {
		assertTrue(
				ShaderSplit.of(vertex, fragment.replace("if (color.a < 0.5f) discard;", "if (color.a < 0.5f) {\ndiscard;\n}")).isEmpty());
	}

	@Test
	void keepsTheVertexPositionOfThePack() {
		var split = ShaderSplit.of(vertex, fragment).orElseThrow();
		assertTrue(split.geometryVertex().contains("gl_Position.xy = TAAJitter(gl_Position.xy, gl_Position.w);"));
	}

	@Test
	void recordsColourPerPixelBecauseGrassSidesFadeToDirt() {
		var split = ShaderSplit.of(vertex, fragment).orElseThrow();
		assertTrue(split.geometryVertex().contains("\nout vec4 damascium_color;"), "interpolated, not flat");
	}

	@Test
	void waitsForVanillaOnlyIfTheLightingReadsNothingVanillaWrites() {
		var sampler = "uniform float far;\nuniform sampler2D colortex4;";
		assertTrue(ShaderSplit.of(vertex, fragment.replace("uniform float far;", sampler)).orElseThrow().waits(), "declared, never read");
		var reads = fragment.replace("uniform float far;", sampler).replace("color.rgb *= N",
				"color += texelFetch(colortex4, ivec2(0), 0);\ncolor.rgb *= N");
		assertFalse(ShaderSplit.of(vertex, reads).orElseThrow().waits());
	}

	private void rejects(String vertex, String fragment, String why) {
		assertTrue(ShaderSplit.of(vertex, fragment).isEmpty(), why);
	}

	@Test
	void leavesShadersAloneItDoesNotUnderstand() {
		rejects(vertex, fragment.replace("color.rgb *= N", "if (color.r > 2.0f) discard;\ncolor.rgb *= N"), "a second discard");
		rejects(vertex, fragment.replace("color.rgb *= N", "color.r += dFdx(playerPos.x);\ncolor.rgb *= N"), "derivatives");
		rejects(vertex, fragment.replace("flat in int mat;", "layout(location = 1) out vec4 iris_FragData1;\nflat in int mat;"),
				"a second output");
		rejects(vertex, fragment.replace("in vec4 glColor;", "in vec4 glColor;\nin vec3 viewVector;"), "an unknown varying");
		rejects(vertex, fragment.replace("iris_FragData0 = color;", "iris_FragData0 = color * gl_FragCoord;"), "whole gl_FragCoord");
		rejects(vertex, fragment.replace("iris_FragData0 = color;", "iris_FragData0 = color;\ngl_FragDepth = 0.5f;"), "own depth");
		rejects(vertex.replace("position = gb", "position = 2.0f * gb"), fragment, "bent world");
		rejects(vertex.replace("mat = int", "gl_Position.y += 1.0f;\nmat = int"), fragment, "moved after projection");
		rejects(vertex, fragment.replace("far * 0.6f", "far * 0.6f + 1.0f"), "unknown fade distance");
	}

	@Test
	void knowsWhenLodsStandWhereDhPutThem() {
		assertTrue(ShaderSplit.keepsPositions(vertex));
		assertTrue(ShaderSplit.keepsPositions(vertex.replace("gl_Position.xy = TAAJitter(gl_Position.xy, gl_Position.w);\n", "")));
		assertFalse(ShaderSplit.keepsPositions(vertex.replace("mat = int", "position.y -= 5.0f;\nmat = int").replace("gl_Position = dh",
				"position.y -= 1.0f;\ngl_Position = dh")));
	}
}
