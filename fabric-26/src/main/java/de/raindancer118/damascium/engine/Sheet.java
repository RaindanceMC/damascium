package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.joml.Vector4f;

/** A picture that shaders draw and others read, without a depth. */
final class Sheet implements AutoCloseable {
	/** For colors beyond 1. */
	static final GpuFormat LIGHT = GpuFormat.RG11B10_FLOAT;

	final int width;
	final int height;
	final GpuTexture texture;
	final GpuTextureView view;

	Sheet(String name, GpuFormat format, int width, int height) {
		this.width = width;
		this.height = height;
		var device = RenderSystem.getDevice();
		texture = device.createTexture(name,
				GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, format, width, height, 1,
				1);
		view = device.createTextureView(texture);
		device.createCommandEncoder().clearColorTexture(texture, new Vector4f());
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
