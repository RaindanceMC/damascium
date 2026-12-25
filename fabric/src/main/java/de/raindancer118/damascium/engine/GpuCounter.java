package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.stream.IntStream;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * The number of the last thing that the graphics card got to. It copies the number into memory that the game reads, which costs neither of
 * them anything, but says nothing about what else is done. See docs/PROOF.md, lemma 50.
 */
final class GpuCounter {
	/** After that the numbers begin again. A power of two. */
	static final int NUMBERS = 1024;

	/** Holds each number at its place, for the card to copy. */
	private final int numbers = GL45C.glCreateBuffers();
	private final int buffer = GL45C.glCreateBuffers();
	/** Where the card writes, or 0 if the driver shares no memory. */
	private final long written;

	private GpuCounter() {
		GL45C.glNamedBufferStorage(numbers, IntStream.range(0, NUMBERS).toArray(), 0);
		int flags = GL30C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
		// In the memory of the processor, so looking does not cross the bus
		GL45C.glNamedBufferStorage(buffer, new int[1], flags | GL44C.GL_CLIENT_STORAGE_BIT);
		ByteBuffer mapped = GL45C.glMapNamedBufferRange(buffer, 0, Integer.BYTES, flags);
		written = mapped == null ? 0 : MemoryUtil.memAddress(mapped);
	}

	/** @return null if the card cannot do that */
	static GpuCounter create() {
		var can = GL.getCapabilities();
		if (!can.OpenGL45 && !(can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage)) {
			return null;
		}
		var counter = new GpuCounter();
		return counter.written == 0 ? null : counter;
	}

	/** Lets the card note this number when it gets here. */
	void note(long number) {
		GL45C.glCopyNamedBufferSubData(numbers, buffer, (long) place(number) * Integer.BYTES, 0, Integer.BYTES);
	}

	/** @param number of one of the last few, or 0 for the one before the first */
	boolean isAt(long number) {
		return isAt(MemoryUtil.memGetInt(written), number);
	}

	static boolean isAt(int written, long number) {
		return place(written - number) < NUMBERS / 2;
	}

	private static int place(long number) {
		return (int) (number & NUMBERS - 1);
	}
}
