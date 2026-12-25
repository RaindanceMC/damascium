package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * When the graphics card gets to a place among its commands. It writes the time into memory that the game reads. Whoever asks the driver
 * instead waits until its own thread has caught up, which takes up to a third of a frame if there is little to draw. See docs/PROOF.md,
 * lemma 50.
 */
public final class GpuClock {
	/** So many stamps are kept, a lot more than belong to the frames on their way. */
	static final int KEPT = 256;

	private static final int[] QUERIES = new int[KEPT];
	private static int buffer;
	/** Where the card writes, or 0 if only the driver can be asked. */
	private static long times;
	private static long next;
	/** The first stamp whose time the card has not been told to write. */
	private static long unwritten;

	private GpuClock() {}

	/** @return whether a look at a stamp costs nothing */
	static boolean isDirect() {
		prepare();
		return times != 0;
	}

	/**
	 * Lets the card note when it is done with everything so far. The game gets to know that after the frame.
	 * @return the number of the stamp, for {@link #isKnown} and {@link #nanos}
	 */
	public static long stamp() {
		prepare();
		if (times != 0) {
			MemoryUtil.memPutLong(address(next), 0);
		}
		GL33C.glQueryCounter(QUERIES[slot(next)], GL33C.GL_TIMESTAMP);
		return next++;
	}

	/**
	 * Has the card write the times of all stamps so far. It finishes everything else before it does so, which would take longer in the
	 * middle of a frame than to wait for the driver. So this belongs to its end.
	 */
	static void write() {
		if (times == 0) {
			return;
		}
		for (; unwritten < next; unwritten++) {
			int slot = slot(unwritten);
			GL45C.glGetQueryBufferObjectui64v(QUERIES[slot], buffer, GL15C.GL_QUERY_RESULT, (long) slot * Long.BYTES);
		}
	}

	/** @return false if so many have come since that the time is gone */
	public static boolean isKept(long stamp) {
		return isKept(stamp, next);
	}

	/** @return whether the card was there */
	public static boolean isKnown(long stamp) {
		if (!isKept(stamp)) {
			return true;
		}
		return times != 0 ? MemoryUtil.memGetLong(address(stamp)) != 0
				: GL15C.glGetQueryObjecti(QUERIES[slot(stamp)], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0;
	}

	/** @param stamp that is known and kept */
	public static long nanos(long stamp) {
		return times != 0 ? MemoryUtil.memGetLong(address(stamp))
				: GL33C.glGetQueryObjecti64(QUERIES[slot(stamp)], GL15C.GL_QUERY_RESULT);
	}

	static boolean isKept(long stamp, long next) {
		return next - stamp <= KEPT;
	}

	static int slot(long stamp) {
		return (int) (stamp & KEPT - 1);
	}

	private static long address(long stamp) {
		return times + (long) slot(stamp) * Long.BYTES;
	}

	private static void prepare() {
		if (QUERIES[0] != 0) {
			return;
		}
		GL15C.glGenQueries(QUERIES);
		var can = GL.getCapabilities();
		if (can.OpenGL45 || can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage && can.GL_ARB_query_buffer_object) {
			int flags = GL30C.GL_MAP_READ_BIT | GL30C.GL_MAP_WRITE_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
			buffer = GL45C.glCreateBuffers();
			// In the memory of the processor, so looking does not cross the bus
			GL45C.glNamedBufferStorage(buffer, (long) KEPT * Long.BYTES, flags | GL44C.GL_CLIENT_STORAGE_BIT);
			ByteBuffer mapped = GL45C.glMapNamedBufferRange(buffer, 0, (long) KEPT * Long.BYTES, flags);
			times = mapped == null ? 0 : MemoryUtil.memAddress(mapped);
		}
	}
}
