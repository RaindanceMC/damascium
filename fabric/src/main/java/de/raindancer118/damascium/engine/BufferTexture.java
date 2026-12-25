package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL45C;

/** Lets shaders read a buffer as a texture. Every graphics card can do that, storage buffers are newer. */
final class BufferTexture {
	/** Counted from the last one, no shader pack uses that many. */
	private final int unit;
	private final int format;
	private final int texture = GpuFeatures.OLD ? GL11C.glGenTextures() : GL45C.glCreateTextures(GL31C.GL_TEXTURE_BUFFER);
	private int shown;

	/** @param rank tells apart what one program reads at once, from 0 on */
	BufferTexture(int format, int rank) {
		this.format = format;
		unit = unit(rank);
	}

	/** @return one that nobody else uses, counted from the last one */
	static int unit(int rank) {
		return GL11C.glGetInteger(GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) - 1 - rank;
	}

	/** How many of them a shader can reach in one buffer. */
	static long most() {
		return GL11C.glGetInteger(GL31C.GL_MAX_TEXTURE_BUFFER_SIZE);
	}

	/** @param name what the shader calls the texture */
	void bind(Program program, String name, Buffer buffer) {
		boolean moved = shown != buffer.id();
		shown = buffer.id();
		if (moved && !GpuFeatures.OLD) {
			GL45C.glTextureBuffer(texture, format, shown);
		}
		show(unit, GL31C.GL_TEXTURE_BUFFER, texture);
		if (moved && GpuFeatures.OLD) {
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
			GL31C.glTexBuffer(GL31C.GL_TEXTURE_BUFFER, format, shown);
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
		}
		program.set(name, unit);
	}

	/** Binds a texture where Minecraft does not look. */
	static void show(int unit, int target, int texture) {
		if (!GpuFeatures.OLD) {
			GL45C.glBindTextureUnit(unit, texture);
			return;
		}
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
		GL11C.glBindTexture(target, texture);
		// Minecraft only knows the first twelve
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
	}

	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
