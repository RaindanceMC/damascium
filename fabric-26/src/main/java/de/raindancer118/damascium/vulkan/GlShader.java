package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import de.raindancer118.damascium.engine.GlState;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;

/** A compute shader for OpenGL. */
final class GlShader extends ComputeShader {
	final int program;

	GlShader(String name, String source, int pushed, Slot[] slots) {
		super(pushed, slots);
		if (pushed > GlCard.MOST_PUSHED) {
			throw new IllegalArgumentException(name + " wants too much with every run");
		}
		int shader = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER);
		// The shaders ask for Vulkan where they really want to know whether everything comes in blocks. For whole numbers and pairs of them
		// the layout is the same
		GL20C.glShaderSource(shader, "#version 430 core\n#define VULKAN\n#define CLASSIC_DEPTH\n"
				+ source.replace("layout(push_constant)", "layout(std140, binding = " + GlCard.PUSHED + ")"));
		GL20C.glCompileShader(shader);
		if (GL20C.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == 0) {
			var message = GL20C.glGetShaderInfoLog(shader);
			GL20C.glDeleteShader(shader);
			throw new IllegalStateException(name + " does not compile: " + message);
		}
		program = GL20C.glCreateProgram();
		GL20C.glAttachShader(program, shader);
		GL20C.glLinkProgram(program);
		GL20C.glDeleteShader(shader);
		if (GL20C.glGetProgrami(program, GL20C.GL_LINK_STATUS) == 0) {
			var message = GL20C.glGetProgramInfoLog(program);
			GL20C.glDeleteProgram(program);
			throw new IllegalStateException(name + " does not link: " + message);
		}
	}

	@Override
	Bound bind(Object[] things) {
		return new Filled(things);
	}

	/** The driver waits until nobody uses it any more. */
	@Override
	public void close() {
		GL20C.glDeleteProgram(program);
	}

	/** OpenGL has no sets, everything is bound again for each run. */
	final class Filled extends Bound {
		private final Object[] things;

		private Filled(Object[] things) {
			this.things = things;
		}

		GlShader kernel() {
			return GlShader.this;
		}

		void bind() {
			for (int i = 0; i < slots.length; i++) {
				switch (slots[i]) {
					case NONE -> {
					}
					case STORAGE -> GL31C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, i, GlCard.handle((GpuBuffer) things[i]));
					case UNIFORM -> GL31C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, i, GlCard.handle((GpuBuffer) things[i]));
					case PICTURE -> {
						GlState._activeTexture(GL33C.GL_TEXTURE0 + i);
						GlState._bindTexture(((GlTexture) ((GpuTextureView) things[i]).texture()).glId());
						GL33C.glBindSampler(i, ((GlSampler) RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)).getId());
					}
				}
			}
		}

		/** Samplers outrank what a texture itself asks for, so whoever draws next would read its own ones wrong. */
		void release() {
			for (int i = 0; i < slots.length; i++) {
				if (slots[i] == Slot.PICTURE) {
					GL33C.glBindSampler(i, 0);
				}
			}
		}

		@Override
		public void close() {}
	}
}
