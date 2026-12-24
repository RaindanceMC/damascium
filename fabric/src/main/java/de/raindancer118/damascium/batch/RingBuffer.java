package de.raindancer118.damascium.batch;

import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * Memory the processor writes and the graphics card reads once. It stays mapped, so nothing is copied and nothing allocated,
 * and it is used in turns, so nobody has to wait for the other.
 */
public final class RingBuffer {
	private static final int TURNS = 4;

	private int id;
	private long address;
	private int turnBytes;
	private int turn;
	private int at;
	private final long[] fences = new long[TURNS];

	public RingBuffer(int turnBytes) {
		create(turnBytes);
	}

	private void create(int turnBytes) {
		this.turnBytes = turnBytes;
		long size = (long) TURNS * turnBytes;
		int flags = GL44C.GL_MAP_WRITE_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		id = GL45C.glCreateBuffers();
		GL45C.glNamedBufferStorage(id, size, flags);
		address = GL45C.nglMapNamedBufferRange(id, 0, size, flags);
		if (address == MemoryUtil.NULL) {
			throw new IllegalStateException("The graphics card shares no memory");
		}
		turn = 0;
		at = 0;
	}

	/**
	 * @param align a divisor of the size of a turn.
	 * @return where to write in this buffer, see {@link #address}. Draw before taking more.
	 */
	public int take(int bytes, int align) {
		int start = (at + align - 1) / align * align;
		if (start + bytes > turnBytes) {
			start = 0;
			if (bytes > turnBytes) {
				grow(bytes, align);
			} else {
				nextTurn();
			}
		}
		at = start + bytes;
		return turn * turnBytes + start;
	}

	public long address(int offset) {
		return address + offset;
	}

	public int id() {
		return id;
	}

	private void nextTurn() {
		fences[turn] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		turn = (turn + 1) % TURNS;
		long fence = fences[turn];
		if (fence != 0) {
			GL32C.glClientWaitSync(fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000_000L);
			GL32C.glDeleteSync(fence);
			fences[turn] = 0;
		}
	}

	/** What was drawn from the old buffer still is: the driver keeps it until then. */
	private void grow(int bytes, int align) {
		delete();
		create((Math.max(2 * turnBytes, bytes) + align - 1) / align * align);
	}

	public void delete() {
		for (int i = 0; i < TURNS; i++) {
			if (fences[i] != 0) {
				GL32C.glDeleteSync(fences[i]);
				fences[i] = 0;
			}
		}
		GL45C.glDeleteBuffers(id);
	}
}
