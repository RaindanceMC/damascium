package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MappableRingBuffer;

/** Memory that the processor writes anew for each frame. The card still reads that of the frames before. */
final class FrameMemory implements AutoCloseable {
	private static final int LEAST_BYTES = 1 << 16;

	private final String name;
	private final int usage;
	private MappableRingBuffer frames;
	private final List<GpuBuffer> others = new ArrayList<>();
	/** Whether the current one of the frames is in use. */
	private boolean isUsed;

	FrameMemory(String name, int usage) {
		this.name = name;
		this.usage = usage | GpuBuffer.USAGE_MAP_WRITE;
	}

	/** @return a buffer of at least that size, good until {@link #endFrame} */
	GpuBuffer next(int bytes) {
		if (isUsed) {
			// A picture within the picture, like one side of a panorama
			return another(bytes);
		}
		if (frames == null || frames.size() < bytes) {
			if (frames != null) {
				frames.close();
				frames = null;
			}
			int room = Math.max(LEAST_BYTES, bytes + bytes / 2);
			ComputeDevice.before.accept(room);
			frames = new MappableRingBuffer(() -> name, usage, room);
		}
		isUsed = true;
		return frames.currentBuffer();
	}

	/** @return whether {@link #next} would give one that is only made for it */
	boolean isUsed() {
		return isUsed;
	}

	GpuBuffer another(int bytes) {
		var another = ComputeDevice.buffer(RenderSystem.getDevice(), name, usage, bytes);
		others.add(another);
		return another;
	}

	/** Everything was drawn and submitted. */
	void endFrame() {
		if (isUsed) {
			isUsed = false;
			frames.rotate();
			others.forEach(GpuBuffer::close);
			others.clear();
		}
	}

	long bytes() {
		return frames == null ? 0 : 3L * frames.size();
	}

	@Override
	public void close() {
		if (frames != null) {
			frames.close();
			frames = null;
		}
		others.forEach(GpuBuffer::close);
		others.clear();
	}
}
