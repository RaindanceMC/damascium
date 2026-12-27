package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.lwjgl.opengl.GL11C;

/**
 * Mesa's software OpenGL without any screen, with the device Minecraft would create. All tests share one, as Minecraft keeps it for good.
 */
public final class Software {
	public static final TextureFormat COLOR = TextureFormat.RGBA8;
	public static final TextureFormat DEPTH = TextureFormat.DEPTH32;
	/** Just as large. There are none with numbers, and nothing that reads them. */
	public static final TextureFormat NUMBER = TextureFormat.RGBA8;

	private static GpuDevice device;
	private static String missing;

	private Software() {}

	/** Skips the test if there is none, except where the tests have to run. */
	public static GpuDevice open() throws BackendCreationException {
		if (device == null && missing == null) {
			try {
				RenderSystem.initRenderThread();
				device = Start.device();
			} catch (BackendCreationException failure) {
				if (System.getenv("CI") != null) {
					throw failure;
				}
				missing = failure.getMessage();
			}
		}
		Assumptions.assumeTrue(device != null, () -> "No software OpenGL here: " + missing);
		return device;
	}

	public static GpuDevice openGl() throws BackendCreationException {
		return open();
	}

	/** @param buffer one that can be mapped, after everything that was told to the device so far */
	public static int[] read(GpuBuffer buffer, int count) {
		// In nanoseconds with OpenGL, whatever the parameter is called
		var fence = device.createCommandEncoder().createFence();
		submit();
		Assertions.assertTrue(fence.awaitCompletion(20_000_000_000L));
		var numbers = new int[count];
		try (var view = device.createCommandEncoder().mapBuffer(buffer, true, false)) {
			view.data().asIntBuffer().get(numbers);
		}
		return numbers;
	}

	/** @param data four bytes per pixel */
	public static void write(GpuTexture texture, ByteBuffer data, int mip, int width, int height) {
		device.createCommandEncoder().writeToTexture(texture, data, NativeImage.Format.RGBA, mip, 0, 0, 0, width, height);
	}

	/** Skips the test. */
	public static long taken() {
		return Assumptions.abort("OpenGL does not tell how much memory anything takes");
	}

	static long empty() {
		return taken();
	}

	/** Has everything done that was told to the device so far. */
	public static void submit() {
		GL11C.glFlush();
	}

	/** The same, and nothing that was closed before is left. */
	public static void submitAll() {
		submit();
	}

	/** @return 16 bytes for a short while, which is over */
	static GpuBufferSlice gone() {
		try (var temporary = device.createBuffer(() -> "gone", GpuBuffer.USAGE_COPY_SRC, 16)) {
			return temporary.slice();
		}
	}
}
