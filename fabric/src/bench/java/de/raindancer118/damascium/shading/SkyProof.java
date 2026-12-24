package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.EXTDepthBoundsTest;

/**
 * Paints the holes in the sky with a color that nobody draws, and counts how much of it the terrain leaves. See docs/proof/shading.md, 12.
 */
public final class SkyProof {
	private static final String VERTEX = "#version 450 core\nvoid main() { gl_Position = vec4(vec2(gl_VertexID & 1, gl_VertexID >> 1) * 4 - 1, 0, 1); }";
	private static final String COLOR = "#version 450 core\nconst vec4 HOLE = vec4(0.7137, 0.0431, 0.9098, 0.2392);\n";
	private static final String PAINT = COLOR + "out vec4 color;\nvoid main() { color = HOLE; }";
	/** Buffers without an alpha answer 1 for it. */
	private static final String COUNT = COLOR + """
			layout(binding = 10) uniform sampler2D Color;
			void main() {
				vec4 there = texelFetch(Color, ivec2(gl_FragCoord.xy), 0);
				if (any(greaterThan(abs(there.rgb - HOLE.rgb), vec3(0.02))) || abs(there.a - HOLE.a) > 0.02 && there.a != 1) discard;
			}
			""";
	/** The largest depth that is not 1. */
	private static final double NEAR = 1 - 0x1p-24;

	private static int paint;
	private static int count;
	private static int array;
	private static int query;
	private static int pictures;
	private static int early;
	private static long painted;
	private static long left;

	private SkyProof() {}

	/** Whether far terrain gets no colors where the near one covers it. */
	public static void coverDistant(boolean on) {
		SkyBehindTerrain.isDistantCovered = on;
	}

	private static int program(String fragment) {
		int program = glCreateProgram();
		for (int type : new int[] {GL_VERTEX_SHADER, GL_FRAGMENT_SHADER}) {
			int shader = glCreateShader(type);
			glShaderSource(shader, type == GL_VERTEX_SHADER ? VERTEX : fragment);
			glCompileShader(shader);
			glAttachShader(program, shader);
			glDeleteShader(shader);
		}
		glLinkProgram(program);
		if (glGetProgrami(program, GL_LINK_STATUS) == 0) {
			throw new IllegalStateException(glGetProgramInfoLog(program));
		}
		return program;
	}

	/** @param isEarly whether the depth has been there since before the sky */
	public static void beforeColors(boolean isEarly) {
		pictures++;
		if (isEarly) {
			early++;
			painted += draw(true);
		}
	}

	public static void afterColors(boolean isEarly) {
		if (isEarly) {
			left += draw(false);
		}
	}

	private static long draw(boolean paints) {
		if (paint == 0) {
			paint = program(PAINT);
			count = program(COUNT);
			array = glCreateVertexArrays();
			query = glCreateQueries(GL_SAMPLES_PASSED);
		}
		var pipeline = Shading.pipeline();
		ScreenQuad.start();
		glDepthMask(false);
		glEnable(EXTDepthBoundsTest.GL_DEPTH_BOUNDS_TEST_EXT);
		EXTDepthBoundsTest.glDepthBoundsEXT(0, NEAR);
		glBindVertexArray(array);
		glUseProgram(paints ? paint : count);
		long pixels = 0;
		for (int bits = pipeline.skyBehindTerrain.lostBuffers(); bits != 0; bits &= bits - 1) {
			int buffer = Integer.numberOfTrailingZeros(bits);
			int texture = pipeline.colors.texture(buffer, pipeline.sidesBefore[buffer]);
			int target = glCreateFramebuffers();
			glNamedFramebufferTexture(target, GL_DEPTH_ATTACHMENT, pipeline.depth(), 0);
			if (paints) {
				glNamedFramebufferTexture(target, GL_COLOR_ATTACHMENT0, texture, 0);
			} else {
				glNamedFramebufferDrawBuffer(target, GL_NONE);
				glBindTextureUnit(10, texture);
			}
			glBindFramebuffer(GL_FRAMEBUFFER, target);
			glViewport(0, 0, pipeline.width(), pipeline.height());
			glBeginQuery(GL_SAMPLES_PASSED, query);
			glDrawArrays(GL_TRIANGLES, 0, 3);
			glEndQuery(GL_SAMPLES_PASSED);
			pixels += glGetQueryObjecti(query, GL_QUERY_RESULT);
			glDeleteFramebuffers(target);
		}
		glDisable(EXTDepthBoundsTest.GL_DEPTH_BOUNDS_TEST_EXT);
		glDepthMask(GlStateManager.DEPTH.mask);
		ScreenQuad.stop();
		return pixels;
	}

	/** @return nothing if no picture had a shader pack */
	public static String result() {
		String text = pictures == 0 ? ""
				: String.format(" | the sky was left out in %d of %d pictures, in %,d pixels each, %d without terrain", early, pictures,
						painted / Math.max(1, early), left);
		pictures = 0;
		early = 0;
		painted = 0;
		left = 0;
		return text;
	}
}
