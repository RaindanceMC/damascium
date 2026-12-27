package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.vulkan.ComputeDevice;

/**
 * A buffer that keeps what is in it when it grows. Where the card can do it, it reserves addresses for all it may ever need and gets memory
 * page by page, see docs/PROOF.md, lemma 45. Everywhere else a larger one takes its place.
 */
final class GrowingBuffer {
	private final String name;
	private final GpuDevice device;
	/** Null with OpenGL. */
	private final ComputeDevice card;
	private final int usage;
	private final boolean isPaged;
	private GpuBuffer buffer;

	/** @param most how many bytes there can ever be */
	GrowingBuffer(String name, GpuDevice device, ComputeDevice card, long most, int usage) {
		this.name = name;
		this.device = device;
		this.card = card;
		this.usage = usage | GpuBuffer.USAGE_COPY_SRC | GpuBuffer.USAGE_COPY_DST;
		buffer = card == null ? null : card.pages(name, most, this.usage);
		isPaged = buffer != null;
	}

	/** @return whether nothing has to be copied to grow */
	boolean isPaged() {
		return isPaged;
	}

	/**
	 * After that, {@link #get} may be another one. Everything that was sent before has to be there already.
	 *
	 * @return false if the card has no memory left
	 */
	boolean grow(long bytes) {
		if (isPaged) {
			return ComputeDevice.reach(buffer, bytes);
		}
		// Left over from an attempt for which another buffer had no room
		if (buffer != null && buffer.size() >= bytes) {
			return true;
		}
		var before = buffer;
		try {
			buffer = card == null ? device.createBuffer(() -> name, usage, bytes) : card.memory(name, bytes, usage);
		} catch (GpuOutOfMemoryException e) {
			if (before == null) {
				throw e;
			}
			return false;
		}
		if (before != null) {
			device.createCommandEncoder().copyToBuffer(before.slice(), buffer.slice(0, before.size()));
			before.close();
		}
		return true;
	}

	/** Nobody needs what is behind that any more. Without pages nothing goes back. */
	void shrink(long bytes) {
		if (isPaged) {
			ComputeDevice.shrink(buffer, bytes);
		}
	}

	GpuBuffer get() {
		return buffer;
	}

	long bytes() {
		return ComputeDevice.filled(buffer);
	}
}
