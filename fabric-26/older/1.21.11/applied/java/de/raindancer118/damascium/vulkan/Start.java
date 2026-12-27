package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import org.junit.jupiter.api.Assertions;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Makes the device Minecraft would create, on Mesa's software OpenGL and without any screen. */
final class Start {
	private static final int SURFACELESS = 0x31DD;
	private static final int OPENGL = 0x30A2;
	private static final int MAJOR = 0x3098;
	private static final int MINOR = 0x30FB;
	private static final int PROFILE = 0x30FD;
	private static final int FORWARD_COMPATIBLE = 0x31B1;
	private static final int END = 0x3038;

	private Start() {}

	/** This GLFW cannot make a context without a screen yet. So the window has none, and Minecraft keeps the one that is there. */
	static GpuDevice device() {
		GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_NULL);
		Assertions.assertTrue(GLFW.glfwInit());
		GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_NO_API);
		long window = GLFW.glfwCreateWindow(256, 256, "", 0, 0);
		Assertions.assertTrue(window != 0);
		makeContext();
		RenderSystem.initRenderer(window, 2, true, (id, type) -> null, true);
		var device = RenderSystem.getDevice();
		Assertions.assertTrue(device.getRenderer().contains("llvmpipe"), device::getRenderer);
		return device;
	}

	/** Like the one of Minecraft's window. LWJGL has a class for this, but the game does not bring it along. */
	private static void makeContext() {
		var egl = Library.loadNative(Start.class, "", "libEGL.so.1");
		try (var stack = MemoryStack.stackPush()) {
			long display = JNI.invokePPP(SURFACELESS, 0L, 0L, egl.getFunctionAddress("eglGetPlatformDisplay"));
			Assertions.assertTrue(display != 0);
			Assertions.assertEquals(1, JNI.invokePPPI(display, 0L, 0L, egl.getFunctionAddress("eglInitialize")));
			Assertions.assertEquals(1, JNI.invokeI(OPENGL, egl.getFunctionAddress("eglBindAPI")));
			var wanted = stack.ints(MAJOR, 3, MINOR, 3, PROFILE, 1, FORWARD_COMPATIBLE, 1, END);
			long context = JNI.invokePPPPP(display, 0L, 0L, MemoryUtil.memAddress(wanted), egl.getFunctionAddress("eglCreateContext"));
			Assertions.assertTrue(context != 0);
			Assertions.assertEquals(1, JNI.invokePPPPI(display, 0L, 0L, context, egl.getFunctionAddress("eglMakeCurrent")));
		}
	}
}
