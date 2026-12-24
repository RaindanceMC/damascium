package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;

/** What the graphics card can do. Calling a function that its driver does not have ends the game. */
public final class GpuFeatures {
	/**
	 * Without compute shaders, storage buffers or changing things without binding them, like every Mac. {@link LegacyRenderer} draws the
	 * terrain then.
	 */
	public static final boolean OLD = Boolean.getBoolean("damascium.old") || !isModern();
	/**
	 * Whether an attribute can stay the same for a whole instance. Minecraft asks for OpenGL 3.2, and many drivers then offer what is newer
	 * only as an extension.
	 */
	static final boolean INSTANCES = GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_instanced_arrays;

	private GpuFeatures() {}

	private static boolean isModern() {
		var can = GL.getCapabilities();
		return (can.OpenGL45 || can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage && can.GL_ARB_compute_shader
				&& can.GL_ARB_shader_storage_buffer_object
				&& can.GL_ARB_multi_draw_indirect && can.GL_ARB_base_instance && can.GL_ARB_clear_buffer_object
				&& can.GL_ARB_shader_image_load_store
				&& can.GL_ARB_vertex_attrib_binding && can.GL_ARB_texture_storage)
				&& GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 4
				&& GL11C.glGetInteger(GL43C.GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS) >= 7;
	}
}
