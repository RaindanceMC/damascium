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
 * A buffer on the graphics card that can grow. Where the card can do it, large ones reserve addresses for all they may ever
 * need and get memory for them page by page: growing neither copies anything nor needs the memory twice.
 */
final class Buffer {
	private static final long PAGE = GpuFeatures.OLD ? 0 : pageSize();
	/** Large ones of the engine before this one. Getting hundreds of megabytes takes a while, and what is in them does not matter. */
	private static final List<Buffer> LEFT = new ArrayList<>();
	/** How much every driver reserves, or more once this one did */
	private static long proven = 1L << 31;

	private int id;
	private long size;
	/** Addresses to grow into, or 0 */
	private long reserved;

	Buffer(long size) {
		id = create(size, 0);
		this.size = size;
	}

	/** How much of a buffer shaders can see. */
	static long limit() {
		long limit = GL32C.glGetInteger64(GL43C.GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
		return PAGE == 0 ? limit : limit / PAGE * PAGE;
	}

	/** Whether {@link #large} ones grow without copying anything */
	static boolean canGrow() {
		return PAGE > 0;
	}

	/** @return how much of that a single buffer can grow to with this driver */
	static long reservable(long wanted) {
		if (wanted > proven) {
			proven = VideoMemory.reservable(pages(wanted), PAGE == 0 ? size -> size < 1L << 32 : Buffer::canReserve);
		}
		return Math.min(wanted, proven);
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

	/** @param most how large it can get */
	static Buffer large(long size, long most) {
		if (PAGE == 0) {
			return new Buffer(size);
		}
		for (var left : LEFT) {
			if (left.reserved == pages(most)) {
				LEFT.remove(left);
				// A little more will be needed soon enough
				if (left.size < size || left.size > size + size / 4) {
					left.commit(size);
				}
				return left;
			}
		}
		var buffer = new Buffer();
		buffer.reserved = pages(most);
		buffer.id = create(buffer.reserved, ARBSparseBuffer.GL_SPARSE_STORAGE_BIT_ARB);
		buffer.commit(size);
		return buffer;
	}

	private Buffer() {
	}

	private static long pageSize() {
		return GL.getCapabilities().GL_ARB_sparse_buffer ? GL11C.glGetInteger(ARBSparseBuffer.GL_SPARSE_BUFFER_PAGE_SIZE_ARB) : 0;
	}

	private static long pages(long size) {
		return PAGE == 0 ? size : (size + PAGE - 1) / PAGE * PAGE;
	}

	private void commit(long needed) {
		long to = pages(needed);
		// Drivers may leave out the variant without binding
		bind(GL31C.GL_COPY_WRITE_BUFFER);
		if (to != size) {
			ARBSparseBuffer.glBufferPageCommitmentARB(GL31C.GL_COPY_WRITE_BUFFER, Math.min(size, to), Math.abs(to - size), to > size);
		}
		size = to;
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

	/** @return whether the buffer is a new one now */
	boolean ensure(long needed, boolean keep) {
		if (needed <= size) {
			return false;
		}
		if (reserved > 0 && pages(needed) <= reserved) {
			commit(needed);
			return false;
		}
		reserved = 0;
		// Only whole numbers can be cleared, and half of a size need not end with one
		long bigger = Math.max(needed, size + size / 2) + 15 & -16;
		int next = create(bigger, 0);
		if (keep) {
			copy(id, next, size);
		}
		GL15C.glDeleteBuffers(id);
		id = next;
		size = bigger;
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
			var native4 = MemoryUtil.memAllocInt(data.length);
			native4.put(data).flip();
			write(0, MemoryUtil.memByteBuffer(native4));
			MemoryUtil.memFree(native4);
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
	void leave() {
		if (reserved > 0) {
			LEFT.add(this);
		} else {
			delete();
		}
	}

	/** Nobody came for these. */
	static void deleteLeft() {
		LEFT.forEach(Buffer::delete);
		LEFT.clear();
	}
}
