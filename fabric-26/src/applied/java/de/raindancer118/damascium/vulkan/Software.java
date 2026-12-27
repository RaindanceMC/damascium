package de.raindancer118.damascium.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import java.nio.ByteBuffer;
import java.util.function.ToLongFunction;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaBudget;
import org.lwjgl.vulkan.VK12;

/** Mesa's software Vulkan, with the device Minecraft would create. All tests share one, as Minecraft keeps it for good. */
public final class Software {
	public static final GpuFormat COLOR = GpuFormat.RGBA8_UNORM;
	public static final GpuFormat DEPTH = GpuFormat.D32_FLOAT;
	/** One number per pixel. */
	public static final GpuFormat NUMBER = GpuFormat.R32_FLOAT;

	private static GpuDevice device;
	private static String missing;

	private Software() {}

	/** Skips the test if there is none, except where the tests have to run. */
	public static GpuDevice open() throws BackendCreationException {
		return open(false);
	}

	/** The same with OpenGL, where shader packs are at home. Each class of tests has a game of its own and may choose. */
	public static GpuDevice openGl() throws BackendCreationException {
		return open(true);
	}

	private static GpuDevice open(boolean isOpenGl) throws BackendCreationException {
		if (device == null && missing == null) {
			try {
				// OpenGL of 26.2 asks for it
				RenderSystem.initRenderThread();
				device = Start.device(isOpenGl);
				RenderSystem.initRenderer(device);
			} catch (BackendCreationException failure) {
				if (System.getenv("CI") != null) {
					throw failure;
				}
				missing = failure.getMessage();
			}
		}
		Assumptions.assumeTrue(device != null, () -> "Nothing in software here: " + missing);
		return device;
	}

	/** @param buffer one that can be mapped, after everything that was told to the device so far */
	public static int[] read(GpuBuffer buffer, int count) {
		// In nanoseconds with Vulkan, whatever the parameter is called
		var fence = device.createCommandEncoder().createFence();
		submit();
		Assertions.assertTrue(fence.awaitCompletion(20_000_000_000L));
		var numbers = new int[count];
		try (var view = buffer.map(true, false)) {
			view.data().asIntBuffer().get(numbers);
		}
		return numbers;
	}

	/** @param data four bytes per pixel */
	public static void write(GpuTexture texture, ByteBuffer data, int mip, int width, int height) {
		device.createCommandEncoder().writeToTexture(texture, data, mip, 0, 0, 0, width, height);
	}

	/** In bytes, what all pictures and buffers together take from {@link #open the device}. */
	public static long taken() {
		return heaps(heap -> heap.statistics().allocationBytes());
	}

	/** In bytes, what Minecraft holds beyond that. */
	static long empty() {
		return heaps(heap -> heap.statistics().blockBytes()) - taken();
	}

	private static long heaps(ToLongFunction<VmaBudget> part) {
		try (var stack = MemoryStack.stackPush()) {
			var heaps = VmaBudget.calloc(VK12.VK_MAX_MEMORY_HEAPS, stack);
			Vma.vmaGetHeapBudgets(((VulkanDevice) ((FrontendGpuDevice) device).backend).vma(), heaps);
			return heaps.stream().mapToLong(part).sum();
		}
	}

	/** Has everything done that was told to the device so far. */
	public static void submit() {
		device.createCommandEncoder().submit();
	}

	/** The same, and nothing that was closed before is left. */
	public static void submitAll() {
		for (int i = 0; i < 4; i++) {
			submit();
		}
	}

	/** @return 16 bytes for a short while, which is over */
	static GpuBufferSlice gone() {
		var data = MemoryUtil.memCalloc(16);
		var temporary = device.createCommandEncoder().transientMemory().uploadStaging(data, 4, GpuBuffer.USAGE_COPY_SRC);
		MemoryUtil.memFree(data);
		submit();
		return temporary;
	}
}
