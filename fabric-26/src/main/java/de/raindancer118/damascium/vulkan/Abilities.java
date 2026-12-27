package de.raindancer118.damascium.vulkan;

import org.lwjgl.opengl.GL;

/**
 * What the driver has beyond the OpenGL 3.3 Minecraft asks for. NVIDIA then says it has no more than that, and offers the rest as
 * extensions.
 */
public final class Abilities {
	private Abilities() {}

	/** Many draws at once, out of a buffer. */
	public static boolean drawsIndirectly() {
		var can = GL.getCapabilities();
		return can.OpenGL43 || can.GL_ARB_multi_draw_indirect && can.GL_ARB_draw_indirect && can.GL_ARB_base_instance;
	}

	/** Kernels that write into buffers. */
	static boolean computes() {
		var can = GL.getCapabilities();
		return can.OpenGL43 || can.GL_ARB_compute_shader && can.GL_ARB_shader_storage_buffer_object && can.GL_ARB_shader_image_load_store;
	}
}
