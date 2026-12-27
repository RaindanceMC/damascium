package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

/** A picture that shaders draw and others read, without a depth. */
final class Sheet implements AutoCloseable {
	/** For colors beyond 1. Minecraft has no format for that yet. */
	static final GpuFormat LIGHT = null;

	final int width;
	final int height;
	final GpuTexture texture;
	final GpuTextureView view;

	Sheet(String name, GpuFormat format, int width, int height) {
		this.width = width;
		this.height = height;
		var device = RenderSystem.getDevice();
		texture = device.createTexture(name,
				GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
				format == LIGHT ? GpuFormat.RGBA8 : format, width, height, 1, 1);
		if (format == LIGHT) {
			GlStateManager._bindTexture(((GlTexture) texture).glId());
			GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R11F_G11F_B10F, width, height, 0, GL11C.GL_RGB, GL11C.GL_FLOAT,
					(ByteBuffer) null);
		}
		view = device.createTextureView(texture);
		device.createCommandEncoder().clearColorTexture(texture, 0);
	}

	/** @return whether somebody can go on with this one, else the next one has to have these measures */
	static boolean fits(Sheet sheet, int width, int height) {
		return sheet != null && sheet.width == width && sheet.height == height;
	}

	@Override
	public void close() {
		view.close();
		texture.close();
	}
}
