package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * The buffers that grow with the number of quads. Where the card can do it they reserve addresses for all they may ever need and get memory
 * page by page, see docs/PROOF.md, lemma 45. Everywhere else a larger one takes the place of each.
 */
final class QuadMemory {
	/** The first number of each quad, see {@link QuadShapes}. */
	static final int HEADS = 0;
	/** The other three. */
	static final int QUADS = 1;
	/** Where each block of quads is, and since when. */
	static final int PLACES = 2;
	/** A bit per quad for what a frame found, and one for what the next one will. */
	static final int BITS = 3;
	/** What each quad belongs to, only for shader packs. */
	static final int MARKS = 5;
	private static final int ALL = 6;
	private static final String[] NAMES = {"heads", "quads", "blocks", "visible", "visible", "marks"};
	/** Bytes per block of quads. */
	private static final int[] BYTES = {Quads.BLOCK * QuadShapes.HEAD_BYTES, Quads.BLOCK * QuadShapes.REST_BYTES, Visibility.BLOCK_BYTES,
		Integer.BYTES, Integer.BYTES, Quads.BLOCK * Integer.BYTES};
	private static final int[] USAGES = {GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER,
		GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER,
		GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER};

	/**
	 * Of the engine before this one. Getting hundreds of megabytes takes a while, and until its last frame is done the card would hold
	 * both.
	 */
	private static QuadMemory left;

	private final GpuDevice device;
	private final ComputeDevice card;
	/** How many quads there can be. */
	private final int limit;
	private final boolean isTested;
	private final boolean isMarked;
	/** Null for a kind that nobody asked for. */
	private final GpuBuffer[] buffers = new GpuBuffer[ALL];
	private final boolean isPaged;
	private int capacity;

	private QuadMemory(GpuDevice device, ComputeDevice card, boolean isTested, boolean isMarked, int limit) {
		this.device = device;
		this.card = card;
		this.isTested = isTested;
		this.isMarked = isMarked;
		this.limit = limit;
		if (card != null) {
			Arrays.setAll(buffers, kind -> has(kind) ? card.pages("Damascium " + NAMES[kind], bytes(kind, limit), usage(kind)) : null);
		}
		isPaged = buffers[QUADS] != null;
	}

	private boolean has(int kind) {
		return kind <= QUADS || (kind == MARKS ? isMarked : isTested);
	}

	/**
	 * @param card null with OpenGL before 4.3.
	 * @param isTested whether somebody finds out which quads can be seen, and needs more than the quads.
	 * @param isMarked whether they have {@link #MARKS}
	 * @param density quads per slot that there will probably be
	 */
	static QuadMemory of(GpuDevice device, ComputeDevice card, boolean isTested, boolean isMarked, float density, int slots, int limit) {
		var memory = left;
		left = null;
		if (memory != null && (memory.device != device || memory.limit != limit
				|| memory.isTested != isTested || memory.isMarked != isMarked)) {
			memory.close();
			memory = null;
		}
		boolean isPaged = memory == null ? card != null && card.hasPages() : memory.isPaged;
		int wanted = Arena.first(density * slots, isPaged, limit);
		// Without pages no more in vain than after growing
		if (memory != null && !isPaged && (memory.capacity < wanted || memory.capacity > Arena.grown(wanted, 0, false, limit))) {
			memory.close();
			memory = null;
		}
		if (memory == null) {
			memory = new QuadMemory(device, card, isTested, isMarked, limit);
		}
		if (memory.capacity > wanted + wanted / 4) {
			memory.shrink(wanted);
		} else if (memory.capacity < wanted && !memory.grow(wanted) && memory.capacity == 0) {
			memory.close();
			throw new GpuOutOfMemoryException("No room for any terrain");
		}
		memory.clear(0);
		return memory;
	}

	/** How much of a buffer that many quads take. */
	static long bytes(int kind, int quads) {
		return (long) quads / Quads.BLOCK * BYTES[kind];
	}

	private static int usage(int kind) {
		return GpuBuffer.USAGE_COPY_SRC | GpuBuffer.USAGE_COPY_DST | USAGES[kind];
	}

	/** What {@link #grow} to that many quads takes until it is done. */
	long added(int larger) {
		int added = isPaged ? larger - capacity : larger;
		long sum = 0;
		for (int kind = 0; kind < ALL; kind++) {
			sum += has(kind) ? bytes(kind, added) : 0;
		}
		return sum;
	}

	/**
	 * All that is stored stays where it is. Without pages {@link #get} has other buffers afterwards, some of them even if it fails.
	 *
	 * @return false if the card has no memory left
	 */
	boolean grow(int larger) {
		try {
			return growAll(larger);
		} catch (RuntimeException failure) {
			ComputeDevice.requireFull(failure);
			return false;
		}
	}

	private boolean growAll(int larger) {
		for (int kind = 0; kind < ALL; kind++) {
			if (!has(kind)) {
				continue;
			}
			if (!isPaged) {
				buffers[kind] = copy(kind, larger);
			} else if (!ComputeDevice.reach(buffers[kind], bytes(kind, larger))) {
				return false;
			}
		}
		int before = capacity;
		capacity = larger;
		if (before > 0) {
			clear(before);
		}
		return true;
	}

	private GpuBuffer copy(int kind, int larger) {
		var from = buffers[kind];
		long bytes = bytes(kind, larger);
		var to = card == null ? ComputeDevice.buffer(device, "Damascium " + NAMES[kind], usage(kind), bytes)
				: card.memory("Damascium " + NAMES[kind], bytes, usage(kind));
		if (from != null) {
			// After a vain attempt it can be larger than what is in use
			long kept = bytes(kind, capacity);
			device.createCommandEncoder().copyToBuffer(from.slice(0, kept), to.slice(0, kept));
			from.close();
		}
		return to;
	}

	/** Nothing behind that was ever drawn. */
	private void clear(int from) {
		if (isTested && from < capacity) {
			var work = card.work();
			for (int kind = BITS; kind < MARKS; kind++) {
				work.fill(buffers[kind], bytes(kind, from), bytes(kind, capacity - from), 0);
			}
			work.finish();
		}
	}

	/** Nobody needs the quads behind that any more. Without pages nothing goes back, and the bits stay as the last list asks for them. */
	void shrink(int smaller) {
		if (isPaged && smaller < capacity) {
			capacity = smaller;
			for (int kind = 0; kind < (isTested ? BITS : PLACES); kind++) {
				ComputeDevice.shrink(buffers[kind], bytes(kind, smaller));
			}
		}
	}

	/** Null for a kind that nobody asked for. */
	GpuBuffer get(int kind) {
		return buffers[kind];
	}

	List<GpuBuffer> buffers() {
		return Arrays.stream(buffers).filter(Objects::nonNull).toList();
	}

	/** Whether there are {@link #MARKS}. */
	boolean isMarked() {
		return isMarked;
	}

	boolean isPaged() {
		return isPaged;
	}

	int capacity() {
		return capacity;
	}

	long bytes() {
		return buffers().stream().mapToLong(ComputeDevice::filled).sum();
	}

	private void close() {
		buffers().forEach(GpuBuffer::close);
	}

	/** Nobody writes here any more, but the next one will need as much. */
	void leave() {
		deleteLeft();
		left = this;
	}

	static void deleteLeft() {
		if (left != null) {
			left.close();
			left = null;
		}
	}
}
