package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.platform.NativeLibrariesBootstrap;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuBackend;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.opengl.GlBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.Assertions;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLInit;

/** Makes the device Minecraft would create, on Mesa's software Vulkan or OpenGL. */
final class Start {
	private Start() {}

	static GpuDevice device(boolean isOpenGl) throws BackendCreationException {
		SharedConstants.tryDetectVersion();
		SDLHints.SDL_SetHint(SDLHints.SDL_HINT_VIDEO_DRIVER, "offscreen");
		Assertions.assertTrue(SDLInit.SDL_Init(SDLInit.SDL_INIT_VIDEO), SDLError::SDL_GetError);
		try {
			NativeLibrariesBootstrap.loadLibraries();
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
		GpuBackend backend = isOpenGl ? new GlBackend() : new VulkanBackend();
		backend.loadLibrary();
		return backend.createDevice(new GpuDebugOptions(2, true, true, true));
	}
}
