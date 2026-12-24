package de.raindancer118.damascium.batch;

import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * Memory that the processor writes and the graphics card reads once. It stays mapped, so nothing is copied and nothing allocated. Both use
 * it in turns, each a quarter at a time, so the processor only waits if the graphics card is three turns behind.
 */
public final class RingBuffer {
	private static final int TURNS = 4;
	private static final long MAX_WAIT_NANOS = 1_000_000_000L;

	/** Signalled when the graphics card is done with a turn. 0 if nobody has to wait for it. */
	private final long[] fences = new long[TURNS];
	private int id;
	private long address;
	private int turnBytes;
	private int turn;
	/** How much of the current turn is in use. */
	private int usedBytes;

	/** @param turnBytes how much can be taken at once without waiting for more memory */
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
		usedBytes = 0;
	}

	/**
	 * @param align a divisor of the size of a turn
	 * @return the offset in this buffer where to write, see {@link #address}. Has to be drawn before the next call.
	 */
	public int take(int bytes, int align) {
		int start = (usedBytes + align - 1) / align * align;
		if (start + bytes > turnBytes) {
			start = 0;
			if (bytes > turnBytes) {
				grow(bytes, align);
			} else {
				nextTurn();
			}
		}
		usedBytes = start + bytes;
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
			GL32C.glClientWaitSync(fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, MAX_WAIT_NANOS);
			GL32C.glDeleteSync(fence);
			fences[turn] = 0;
		}
	}

	/** Starts over with a larger buffer. What was drawn from the old one still appears, because the driver keeps it until then. */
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
