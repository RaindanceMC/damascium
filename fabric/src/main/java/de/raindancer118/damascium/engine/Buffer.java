package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.opengl.ARBSparseBuffer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * A buffer on the graphics card that can grow. Where the card can do it, large ones reserve addresses for all they may ever need and get
 * memory for them page by page: growing neither copies anything nor needs the memory twice.
 */
final class Buffer {
	private static final long PAGE = GpuFeatures.OLD ? 0 : pageSize();
	/** Two gigabytes, which every driver reserves. */
	private static final long ALWAYS_RESERVABLE = 1L << 31;
	/** Large ones of the engine before this one. Getting hundreds of megabytes takes a while, and what is in them does not matter. */
	private static final List<Buffer> RECYCLED = new ArrayList<>();
	/** Known to work with this driver. */
	private static long reservable = ALWAYS_RESERVABLE;

	private int id;
	private long size;
	/** Addresses to grow into, or 0. */
	private long reserved;
	/** Whether some of it may have no memory, see {@link #vacate}. */
	private boolean hasHoles;

	Buffer(long size) {
		id = create(size, 0);
		this.size = size;
	}

	private Buffer(long reserved, long size) {
		id = create(reserved, ARBSparseBuffer.GL_SPARSE_STORAGE_BIT_ARB);
		this.reserved = reserved;
		ensure(size, false);
	}

	/** How much of a buffer shaders can see. */
	static long limit() {
		long limit = GL32C.glGetInteger64(GL43C.GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
		return PAGE == 0 ? limit : limit / PAGE * PAGE;
	}

	/** @return whether {@link #large} ones grow without copying anything */
	static boolean canGrow() {
		return PAGE > 0;
	}

	/** @return how much of that a single buffer can grow to with this driver */
	static long reservable(long wanted) {
		if (wanted > reservable) {
			reservable = VideoMemory.reservable(pages(wanted), PAGE == 0 ? size -> size < 1L << 32 : Buffer::canReserve);
		}
		return Math.min(wanted, reservable);
	}

	private static boolean canReserve(long size) {
		int id = create(size, ARBSparseBuffer.GL_SPARSE_STORAGE_BIT_ARB);
		boolean can = GL45C.glGetNamedBufferParameteri64(id, GL15C.GL_BUFFER_SIZE) == size;
		GL15C.glDeleteBuffers(id);
		if (!can) {
			// Nobody else has to hear about it
			GL11C.glGetError();
		}
		return can;
	}

	/** @param limit how large it can get */
	static Buffer large(long size, long limit) {
		if (PAGE == 0) {
			return new Buffer(size);
		}
		long reserved = pages(limit);
		for (var recycled : RECYCLED) {
			if (recycled.reserved == reserved) {
				RECYCLED.remove(recycled);
				// A little more will be needed soon enough
				if (recycled.size > size + size / 4) {
					recycled.shrink(size);
				} else {
					recycled.ensure(size, false);
				}
				return recycled;
			}
		}
		return new Buffer(reserved, size);
	}

	private static long pageSize() {
		return GL.getCapabilities().GL_ARB_sparse_buffer ? GL11C.glGetInteger(ARBSparseBuffer.GL_SPARSE_BUFFER_PAGE_SIZE_ARB) : 0;
	}

	/** @return a size of whole pages */
	private static long pages(long size) {
		return PAGE == 0 ? size : (size + PAGE - 1) / PAGE * PAGE;
	}

	/**
	 * Gets or gives back memory for the addresses, so that it is enough for that many bytes.
	 * @return false if the card is full
	 */
	private boolean commit(long needed) {
		long to = pages(needed);
		if (to != size && !commit(Math.min(size, to), Math.max(size, to), to > size)) {
			return false;
		}
		size = to;
		return true;
	}

	/**
	 * Pages are always on the card. If other programs have filled it, the driver refuses to give any, and drawing from addresses without
	 * them can crash it.
	 */
	private boolean commit(long from, long to, boolean isNeeded) {
		// Drivers may leave out the variant without binding
		bind(GL31C.GL_COPY_WRITE_BUFFER);
		ARBSparseBuffer.glBufferPageCommitmentARB(GL31C.GL_COPY_WRITE_BUFFER, from, to - from, isNeeded);
		return !isNeeded || !VideoMemory.ranOut();
	}

	/** Gives back the memory of a part, if it came page by page. Until {@link #occupy} nobody may expect anything there. */
	void vacate(long offset, long length) {
		if (reserved == 0) {
			return;
		}
		long from = pages(offset);
		long to = (offset + length) / PAGE * PAGE;
		if (from < to) {
			commit(from, to, false);
			hasHoles = true;
		}
	}

	/**
	 * Gets memory for a part that may have none.
	 * @return whether the buffer is a new one now, which has to be bound again
	 */
	boolean occupy(long offset, long length) {
		return reserved > 0 && !commit(offset / PAGE * PAGE, Math.min(pages(offset + length), size), true) && replace(size, true);
	}

	boolean growsInPlace() {
		return reserved > 0;
	}

	private static int create(long size, int flags) {
		if (GpuFeatures.OLD) {
			int id = GL15C.glGenBuffers();
			GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, id);
			GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, size, GL15C.GL_DYNAMIC_DRAW);
			return id;
		}
		int id = GL45C.glCreateBuffers();
		GL45C.glNamedBufferStorage(id, size, GL44C.GL_DYNAMIC_STORAGE_BIT | flags);
		return id;
	}

	/**
	 * Makes room.
	 * @param keep whether somebody still needs the content
	 * @return whether the buffer is a new one now, which has to be bound again
	 */
	boolean ensure(long needed, boolean keep) {
		if (needed <= size) {
			return false;
		}
		if (reserved > 0 && pages(needed) <= reserved && commit(needed)) {
			return false;
		}
		return replace(growsInPlace() ? needed : Math.max(needed, size + size / 2), keep);
	}

	/**
	 * Goes on with an ordinary buffer. The driver may put that into the memory of the computer, which is slower but works.
	 * @return false if there is no room for that either, then everything stays as it is
	 */
	private boolean replace(long bigger, boolean keep) {
		// Only whole numbers can be cleared, and half of a size need not end with one
		bigger = bigger + 15 & -16;
		int next = create(bigger, 0);
		if (VideoMemory.ranOut()) {
			GL15C.glDeleteBuffers(next);
			return false;
		}
		if (keep) {
			copy(id, next, size);
		}
		GL15C.glDeleteBuffers(id);
		id = next;
		size = bigger;
		reserved = 0;
		return true;
	}

	/** For content nobody needs any more: room for that and an eighth more, and nothing beyond a quarter. */
	void fit(long needed) {
		long roomy = needed + needed / 8;
		if (needed > size) {
			ensure(reserved > 0 ? Math.min(roomy, reserved) : roomy, false);
		} else if (size > needed + needed / 4) {
			shrink(roomy);
		}
	}

	/** Gives back the memory behind that, if it came page by page. */
	void shrink(long needed) {
		if (reserved > 0 && pages(needed) < size) {
			commit(needed);
		}
	}

	void write(long offset, ByteBuffer data) {
		if (GpuFeatures.OLD) {
			GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, id);
			GL15C.glBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, offset, data);
		} else {
			GL45C.glNamedBufferSubData(id, offset, data);
		}
	}

	void write(int[] data) {
		if (data.length > 0) {
			var copy = MemoryUtil.memAllocInt(data.length);
			copy.put(data).flip();
			write(0, MemoryUtil.memByteBuffer(copy));
			MemoryUtil.memFree(copy);
		}
	}

	void clear() {
		GL45C.glClearNamedBufferData(id, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL30C.GL_UNSIGNED_INT, (ByteBuffer) null);
	}

	/** Fills a part with zeros. */
	void clear(long offset, long length) {
		GL45C.glClearNamedBufferSubData(id, GL30C.GL_R32UI, offset, length, GL30C.GL_RED_INTEGER, GL30C.GL_UNSIGNED_INT, (ByteBuffer) null);
	}

	void copyTo(Buffer to, long length) {
		copy(id, to.id, length);
	}

	private static void copy(int from, int to, long length) {
		if (GpuFeatures.OLD) {
			GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, from);
			GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, to);
			GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, 0, 0, length);
		} else {
			GL45C.glCopyNamedBufferSubData(from, to, 0, 0, length);
		}
	}

	/** Both parts must not touch each other. */
	void copyWithin(long from, long to, long length) {
		GL45C.glCopyNamedBufferSubData(id, id, from, to, length);
	}

	void bindStorage(int binding) {
		GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, binding, id);
	}

	/** Only a part of it. A part that is not there yet shows some other one, nobody looks at it. */
	void bindStorage(int binding, long offset, long length) {
		long end = Math.max(size, reserved);
		long from = offset < end ? offset : 0;
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, binding, id, from, Math.min(length, end - from));
	}

	void bind(int target) {
		GL30C.glBindBuffer(target, id);
	}

	int id() {
		return id;
	}

	long size() {
		return size;
	}

	void delete() {
		GL15C.glDeleteBuffers(id);
	}

	/** Instead of {@link #delete}, for somebody who probably needs the same again right away. Nobody else may write to it any more. */
	void recycle() {
		if (reserved > 0 && (!hasHoles || commit(0, size, true))) {
			hasHoles = false;
			RECYCLED.add(this);
		} else {
			delete();
		}
	}

	/** Nobody came for these. */
	static void deleteRecycled() {
		RECYCLED.forEach(Buffer::delete);
		RECYCLED.clear();
	}
}
