package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;

/** Brings things onto the graphics card. OpenGL keeps everything in order by itself, so nothing has to be collected. */
final class Uploads {
	private final GpuDevice device;

	Uploads(GpuDevice device, ComputeDevice card) {
		this.device = device;
	}

	/** @param data is not needed any more afterwards */
	void add(ByteBuffer data, GpuBuffer to, long offset) {
		if (data.hasRemaining()) {
			device.createCommandEncoder().writeToBuffer(to.slice(offset, data.remaining()), data);
		}
	}

	/** The same for some of the numbers in an array. */
	void add(int[] data, int first, int count, GpuBuffer to, long offset) {
		var copy = MemoryUtil.memAlloc(Integer.BYTES * count);
		try {
			copy.asIntBuffer().put(data, first, count);
			add(copy, to, offset);
		} finally {
			MemoryUtil.memFree(copy);
		}
	}

	void flush() {}

	void forget() {}
}
