package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.platform.NativeLibrariesBootstrap;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.opengl.GlBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.Assertions;
import org.lwjgl.glfw.GLFW;

/** Makes the device Minecraft would create, on Mesa's software Vulkan or OpenGL. */
final class Start {
	private Start() {}

	static GpuDevice device(boolean isOpenGl) throws BackendCreationException {
		SharedConstants.tryDetectVersion();
		GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_NULL);
		Assertions.assertTrue(GLFW.glfwInit());
		try {
			NativeLibrariesBootstrap.loadLibraries();
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
		if (isOpenGl) {
			var backend = new GlBackend();
			backend.setWindowHints();
			GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_CREATION_API, GLFW.GLFW_EGL_CONTEXT_API);
			long window = GLFW.glfwCreateWindow(256, 256, "", 0, 0);
			return backend.createDevice(window, (id, type) -> null, new GpuDebugOptions(2, true, true, true), () -> {
			});
		}
		return new VulkanBackend().createDevice(0, (id, type) -> null, new GpuDebugOptions(2, true, true, true), () -> {
		});
	}
}
