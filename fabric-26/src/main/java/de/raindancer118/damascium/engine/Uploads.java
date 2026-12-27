package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.lwjgl.system.MemoryUtil;

/**
 * Collects what has to get onto the graphics card and sends it in one go. Minecraft would make the card wait after every single copy. All
 * of it has to be {@link #flush sent} before the frame is submitted.
 */
final class Uploads {
	private record Copy(GpuBufferSlice from, GpuBuffer to, long offset) {}

	private final GpuDevice device;
	/** null with OpenGL. */
	private final ComputeDevice card;
	private final List<Copy> copies = new ArrayList<>();
	/** Where the ranges written since the last time start and end. */
	private final Map<GpuBuffer, TreeMap<Long, Long>> written = new IdentityHashMap<>();

	Uploads(GpuDevice device, ComputeDevice card) {
		this.device = device;
		this.card = card;
	}

	/** @param data is not needed any more afterwards. Whole numbers of four bytes */
	void add(ByteBuffer data, GpuBuffer to, long offset) {
		if (!data.hasRemaining()) {
			return;
		}
		long end = offset + data.remaining();
		var before = written.computeIfAbsent(to, any -> new TreeMap<>()).lowerEntry(end);
		if (before != null && before.getValue() > offset) {
			// Copies sent together may happen in any order
			flush();
		}
		written.computeIfAbsent(to, any -> new TreeMap<>()).put(offset, end);
		copies.add(new Copy(device.createCommandEncoder().transientMemory().uploadStaging(data, 4, GpuBuffer.USAGE_COPY_SRC), to, offset));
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

	/** Not while a render pass is open. */
	void flush() {
		if (copies.isEmpty()) {
			return;
		}
		try {
			if (card == null) {
				var encoder = device.createCommandEncoder();
				for (var copy : copies) {
					encoder.copyToBuffer(copy.from, copy.to.slice(copy.offset, copy.from.length()));
				}
			} else {
				var work = card.work();
				for (var copy : copies) {
					work.copy(copy.from.buffer(), copy.from.offset(), copy.to, copy.offset, copy.from.length());
				}
				work.finish();
			}
		} finally {
			// Or it would fail with each picture from now on
			forget();
		}
	}

	/** Drops everything since the last time. What it was copied to does not count any more. */
	void forget() {
		copies.clear();
		written.clear();
	}
}
