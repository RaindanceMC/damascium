package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.util.List;
import java.util.Map;

/**
 * How far away the middle of the picture is, for lenses that focus slowly. One pixel follows the depth without leaving the graphics card.
 */
final class CenterDepth {
	private final PipelinePrograms.Handle program;
	/** One is read while the other one is drawn into. */
	private final int[] textures = new int[2];
	private final int[] framebuffers = new int[2];
	/** The texture with the depth of the last picture. */
	private int current;

	/** @param halfLife tenths of a second until half of the way to another depth is done */
	CenterDepth(PipelinePrograms programs, WorldUniforms world, float halfLife) {
		world.values.put("damascium_part",
				UniformValue.floats(1, false, to -> to[0] = 1 - (float) Math.exp(-Math.log(2) / (halfLife * 0.1) * world.frameTime)));
		var units = Map.of("depthtex0", TextureUnits.DEPTHS, "iris_centerDepthSmooth", TextureUnits.CENTER_DEPTH);
		program = programs.add("the center depth", CenterDepth::shader, List.of(), any -> sampler -> units.get(sampler.name()));
	}

	private static Shader shader() {
		var shader = new Shader();
		shader.sources.put(Stage.VERTEX, """
				#version 330 core
				void main() {
					gl_Position = vec4(vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0, 0.0, 1.0);
				}
				""");
		shader.sources.put(Stage.FRAGMENT, """
				#version 330 core
				uniform sampler2D depthtex0;
				uniform sampler2D iris_centerDepthSmooth;
				uniform float damascium_part;
				layout(location = 0) out float result;
				void main() {
					float depth = texture(depthtex0, vec2(0.5)).r;
					float before = texelFetch(iris_centerDepthSmooth, ivec2(0), 0).r;
					result = isnan(before) ? depth : mix(before, depth, damascium_part);
				}
				""");
		shader.samplers.add(new Shader.Uniform("sampler2D", "depthtex0", 1, ""));
		shader.samplers.add(new Shader.Uniform("sampler2D", "iris_centerDepthSmooth", 1, ""));
		return shader;
	}

	void create() {
		for (int i = 0; i < 2; i++) {
			textures[i] = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(textures[i], 1, GL_R32F, 1, 1);
			glTextureParameteri(textures[i], GL_TEXTURE_MIN_FILTER, GL_NEAREST);
			glTextureParameteri(textures[i], GL_TEXTURE_MAG_FILTER, GL_NEAREST);
			glClearTexImage(textures[i], 0, GL_RED, GL_FLOAT, new float[] {Float.NaN});
			framebuffers[i] = glCreateFramebuffers();
			glNamedFramebufferTexture(framebuffers[i], GL_COLOR_ATTACHMENT0, textures[i], 0);
		}
	}

	void begin(TextureUnits units) {
		units.bind(TextureUnits.CENTER_DEPTH, textures[current]);
	}

	/** Goes a step towards the depth of this picture. */
	void measure(TextureUnits units, int picture) {
		ScreenQuad.start();
		glBindFramebuffer(GL_FRAMEBUFFER, framebuffers[1 - current]);
		glViewport(0, 0, 1, 1);
		program.linked.use(picture);
		ScreenQuad.draw();
		ScreenQuad.stop();
		current = 1 - current;
		begin(units);
	}

	void delete() {
		glDeleteTextures(textures);
		glDeleteFramebuffers(framebuffers);
	}
}
