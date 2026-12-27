package de.raindancer118.damascium.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;

/**
 * Minecraft's graphics card beyond what Minecraft's own interface offers: storage buffers and compute. The backends are not meant for
 * others and change with every drop, so nothing outside of this package names their classes.
 */
public abstract class ComputeDevice {
	/** Goes with Minecraft's kinds of use for a buffer, which end far below. OpenGL needs no word about it. */
	public static final int USAGE_STORAGE = 1 << 30;

	/** Whether to use {@link #pages} where the card has them. */
	public static boolean wantsPages = Boolean.parseBoolean(System.getProperty("damascium.pages", "true"));

	/** In bytes, what the graphics card has for itself, 0 if nobody knows, and how much of that is free. */
	public record Memory(long all, long free) {}

	/** A buffer from {@link #pages}. */
	interface Paged {
		boolean reach(long bytes);

		void shrink(long bytes);

		long filled();
	}

	/**
	 * @return the same one for the same device. null if another mod put a device of its own in between, or if Minecraft itself draws the
	 * terrain with it, which it does with OpenGL from 26.2 on
	 */
	public static ComputeDevice of(GpuDevice device) {
		return VulkanCard.open(device);
	}

	/** @return the same for shader packs, which only draw with OpenGL. null if it cannot do it */
	public static ComputeDevice forPacks(GpuDevice device) {
		return GlCard.open(device);
	}

	/** Corners are rounded to this fraction of a pixel, as a power of two. */
	public abstract int subpixelBits();

	/** The most bytes of a buffer that kernels can reach. */
	public abstract long largestStorage();

	/** The most values of a buffer that shaders can read one by one. */
	public abstract int texels();

	/** The most draws that one command can take from a buffer. */
	public abstract int draws();

	/** Whether draws from a buffer may start with any instance. */
	public abstract boolean startsAnywhere();

	/** @return null if the engine has to ask by itself */
	public abstract Memory memory();

	/** A buffer that kernels may write to. Minecraft can draw from it like from its own. */
	public abstract GpuBuffer memory(String name, long size, int usage);

	/** Whether there can be {@link #pages}. */
	public abstract boolean hasPages();

	/**
	 * The same as {@link #memory(String, long, int)} with addresses for all it may ever need. There is only memory behind them as far as
	 * somebody asked {@link #reach}.
	 *
	 * @return null if this card cannot do that
	 */
	public abstract GpuBuffer pages(String name, long most, int usage);

	/**
	 * What is there already stays where it is.
	 *
	 * @param buffer from {@link #pages}
	 * @return false if there is no memory left
	 */
	public static boolean reach(GpuBuffer buffer, long bytes) {
		return ((Paged) buffer).reach(bytes);
	}

	/** Gives back the memory behind that. From now on nobody may use it, frames on their way still can. */
	public static void shrink(GpuBuffer buffer, long bytes) {
		((Paged) buffer).shrink(bytes);
	}

	/** How much memory a buffer has, which is not its size if it comes from {@link #pages}. */
	public static long filled(GpuBuffer buffer) {
		return buffer instanceof Paged paged ? paged.filled() : buffer.size();
	}

	/**
	 * @param source without the version
	 * @param pushed bytes that come with every run, at most 128
	 * @param slots what is at the bindings 0, 1, ...
	 */
	public abstract ComputeShader kernel(String name, String source, int pushed, ComputeShader.Slot... slots);

	public abstract ComputeCommands work();
}
