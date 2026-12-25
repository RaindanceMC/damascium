package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;

/** A picture that shaders draw and others read, with colors beyond 1 and without a depth. */
final class Sheet {
	final int width;
	final int height;
	final int texture = GL11C.glGenTextures();
	private final int framebuffer = GL30C.glGenFramebuffers();

	Sheet(int width, int height) {
		this.width = width;
		this.height = height;
		GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
		GlStateManager._bindTexture(texture);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R11F_G11F_B10F, width, height, 0, GL11C.GL_RGB, GL11C.GL_FLOAT,
				(ByteBuffer) null);
		GlStateManager._bindTexture(0);
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, texture, 0);
		RenderSystem.clearColor(0, 0, 0, 0);
		RenderSystem.clear(GL11C.GL_COLOR_BUFFER_BIT, false);
	}

	/** Whoever binds it also binds what was there before. */
	void bind() {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
		GlStateManager._viewport(0, 0, width, height);
	}

	void delete() {
		GL30C.glDeleteFramebuffers(framebuffer);
		GL11C.glDeleteTextures(texture);
	}
}
