package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** A compute shader, ready to run. */
public abstract class ComputeShader implements AutoCloseable {
	public enum Slot {
		/** Nothing the shader knows about. */
		NONE,
		STORAGE,
		UNIFORM,
		/** A texture, read texel by texel. */
		PICTURE
	}

	/** A kernel together with what it works on. */
	public abstract static class Bound implements AutoCloseable {
		@Override
		public abstract void close();
	}

	final Slot[] slots;
	final int pushed;

	ComputeShader(int pushed, Slot[] slots) {
		this.pushed = pushed;
		this.slots = slots.clone();
	}

	/**
	 * Costs something, so keep it until one of them is replaced.
	 *
	 * @param things a {@link GpuTextureView} for a picture, null where there is nothing, and a {@link GpuBuffer} everywhere else
	 */
	public final Bound with(Object... things) {
		if (things.length != slots.length) {
			throw new IllegalArgumentException(slots.length + " things wanted, not " + things.length);
		}
		return bind(things.clone());
	}

	abstract Bound bind(Object[] things);

	final void check(int[] pushed) {
		if (4 * pushed.length != this.pushed) {
			throw new IllegalArgumentException(this.pushed + " bytes wanted, not " + 4 * pushed.length);
		}
	}

	@Override
	public abstract void close();
}
