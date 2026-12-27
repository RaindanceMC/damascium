package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.opengl.GlBackend;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.device.GpuDevice;
import org.junit.jupiter.api.Assertions;
import org.lwjgl.glfw.GLFW;

/** Makes the device Minecraft would create, on Mesa's software OpenGL and without any screen. */
final class Start {
	private Start() {}

	static GpuDevice device() throws BackendCreationException {
		GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_NULL);
		Assertions.assertTrue(GLFW.glfwInit());
		var backend = new GlBackend();
		backend.setWindowHints();
		GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_CREATION_API, GLFW.GLFW_EGL_CONTEXT_API);
		long window = GLFW.glfwCreateWindow(256, 256, "", 0, 0);
		if (window == 0) {
			throw new BackendCreationException("no window");
		}
		var device = backend.createDevice(window, (id, type) -> null, new GpuDebugOptions(2, true, true));
		Assertions.assertTrue(device.getRenderer().contains("llvmpipe"), device::getRenderer);
		RenderSystem.initRenderer(device);
		return device;
	}
}
