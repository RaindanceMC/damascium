package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Lets only one finished frame wait for the graphics card instead of the three that drivers take in, so what is on the
 * screen follows the mouse sooner. Lemma 12 says why that costs no frames.
 */
public final class Ahead {
	/** Longer than a nap can be late */
	private static final long SPIN_NANOS = 150_000;
	private static final int NAP_NANOS = 50_000;
	/** A card that hangs, or a driver that keeps its writes to itself, must not stop the game. */
	private static final long PATIENCE_NANOS = 200_000_000;

	/** A frame that comes too late for the card counts as much as this many that come in time. */
	private static final int LATE = 16;
	private static final int TOO_LATE = 2 * LATE;
	/** For how many frames a second one may wait after that. */
	private static final int RELIEF = 600;

	public static boolean on = true;

	private static Boolean usable;
	private static int buffer;
	/** Where the card writes the number of each frame it is done with. */
	private static long done;
	private static int frame;
	private static int lateness;

	private Ahead() {
	}

	/** Last command of a frame, before the buffers are swapped. */
	public static void handOver() {
		if (usable == null) {
			prepare();
		}
		if (usable) {
			lateness = lateness(lateness, MemoryUtil.memGetInt(done) == frame);
			frame++;
			try (var stack = MemoryStack.stackPush()) {
				GL45C.glClearNamedBufferSubData(buffer, GL30C.GL_R32UI, 0, Integer.BYTES, GL30C.GL_RED_INTEGER, GL30C.GL_UNSIGNED_INT, stack.ints(frame));
			}
		}
	}

	/** After the swap, before the game looks at mouse and keyboard for the next frame. */
	public static void catchUp() {
		if (!on || !usable) {
			return;
		}
		long start = System.nanoTime();
		try {
			while (!mayStart(frame, MemoryUtil.memGetInt(done), lateness)) {
				long waited = System.nanoTime() - start;
				if (waited < SPIN_NANOS) {
					Thread.onSpinWait();
				} else if (waited < PATIENCE_NANOS) {
					// Finer than parkNanos on Windows
					Thread.sleep(0, NAP_NANOS);
				} else {
					usable = MemoryUtil.memGetInt(done) != 0;
					return;
				}
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	/** @param handed the last frame handed over, @param finished the last one the card is done with */
	static boolean mayStart(int handed, int finished, int lateness) {
		return handed - finished <= (lateness > TOO_LATE ? 2 : 1);
	}

	/**
	 * Where the processor needs about as long as the card, one waiting frame is not enough: whenever the next one takes a little
	 * longer, the card has nothing to do.
	 *
	 * @param idle whether the card was done with everything before it got this frame
	 */
	static int lateness(int before, boolean idle) {
		if (!idle) {
			return Math.max(0, before - 1);
		}
		return before + LATE > TOO_LATE ? TOO_LATE + RELIEF : before + LATE;
	}

	private static void prepare() {
		var can = GL.getCapabilities();
		usable = can.OpenGL45 || can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage && can.GL_ARB_clear_buffer_object;
		if (usable) {
			int flags = GL30C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
			buffer = GL45C.glCreateBuffers();
			// In the memory of the processor, so looking does not cross the bus
			GL45C.glNamedBufferStorage(buffer, new int[1], flags | GL44C.GL_CLIENT_STORAGE_BIT);
			ByteBuffer mapped = GL45C.glMapNamedBufferRange(buffer, 0, Integer.BYTES, flags);
			usable = mapped != null;
			done = usable ? MemoryUtil.memAddress(mapped) : 0;
		}
	}
}
