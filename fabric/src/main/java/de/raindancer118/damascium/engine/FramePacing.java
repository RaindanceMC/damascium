package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Lets only one finished frame wait for the graphics card instead of the three that drivers take in, so what is on the screen follows the
 * mouse sooner. If the card has much more to do than the processor, not even that one is begun before it is needed. Lemmas 12 and 36 say
 * why that costs no frames.
 */
public final class FramePacing {
	/** Longer than a nap can be late. */
	private static final long SPIN_NANOS = 150_000;
	/** A card that hangs, or a driver that keeps its writes to itself, must not stop the game. */
	private static final long PATIENCE_NANOS = 200_000_000;

	/** What the card writes into {@link #buffer}. */
	private static final int DONE = 0;
	private static final int REACHED = Integer.BYTES;
	private static final int LONG_NANOS = 4_000_000;

	public static boolean on = true;

	private static Boolean usable;
	private static int buffer;
	/** Where the card writes the number of each frame it is done with, and of the last one in which it got to the wanted mark. */
	private static long written;
	/** The last one that was handed over. */
	private static int frame;
	private static final Lateness LATENESS = new Lateness();
	private static final FrameStart REST = new FrameStart();
	private static final GpuTimestamps STAMPS = new GpuTimestamps();
	private static final GpuWait NAPS = new GpuWait();
	private static int marks;
	private static int wanted = FrameStart.NONE;
	private static boolean isMarked;
	private static long begun = System.nanoTime();

	private FramePacing() {}

	/** @return when the frame began, as {@link System#nanoTime} */
	static long frameBegin() {
		return begun;
	}

	/** Between two parts of a picture that may take the card long. */
	public static void mark() {
		if (usable == null || !usable || marks == FrameStart.MOST_MARKS) {
			return;
		}
		STAMPS.mark();
		if (marks++ == wanted) {
			write(REACHED, frame + 1);
			isMarked = true;
		}
	}

	/** Last command of a frame, before the buffers are swapped. */
	public static void handOver() {
		if (usable == null) {
			prepare();
		}
		if (usable) {
			long now = System.nanoTime();
			REST.prepared(now - begun);
			LATENESS.frame(isCardWaiting(), now);
			STAMPS.end(REST);
			write(DONE, ++frame);
		}
	}

	private static void write(int where, int number) {
		try (var stack = MemoryStack.stackPush()) {
			GL45C.glClearNamedBufferSubData(buffer, GL30C.GL_R32UI, where, Integer.BYTES, GL30C.GL_RED_INTEGER, GL30C.GL_UNSIGNED_INT,
					stack.ints(number));
		}
	}

	private static int read(int where) {
		return MemoryUtil.memGetInt(written + where);
	}

	/** @return true if the card has nothing left to do, so the time it takes for this frame does not matter yet */
	static boolean isCardWaiting() {
		return usable != null && usable && read(DONE) == frame;
	}

	/** After the swap, before the game looks at mouse and keyboard for the next frame. */
	public static void catchUp() {
		FrameLimit.next();
		boolean decides = usable && on && Settings.get().framesAhead == 0;
		if (decides) {
			await();
		}
		long now = System.nanoTime();
		STAMPS.begin(decides && now - begun >= LONG_NANOS);
		begun = now;
		marks = 0;
		isMarked = false;
		wanted = decides && LATENESS.waiting() == 1 ? REST.mark() : FrameStart.NONE;
	}

	private static void await() {
		long start = System.nanoTime();
		long waited = 0;
		try {
			while (!(isMarked ? isReached(frame, read(DONE), read(REACHED)) : mayStart(frame, read(DONE), LATENESS.waiting()))) {
				if (waited < SPIN_NANOS && NAPS.isShort()) {
					Thread.onSpinWait();
				} else if (waited < PATIENCE_NANOS) {
					// Finer than parkNanos on Windows
					Thread.sleep(0, NAPS.next(waited));
				} else {
					usable = read(DONE) != 0;
					return;
				}
				waited = System.nanoTime() - start;
			}
			NAPS.over(waited);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * @param handed the last frame handed over
	 * @param finished the last one the card is done with
	 * @param waiting how many others may wait
	 */
	static boolean mayStart(int handed, int finished, int waiting) {
		return handed - finished <= waiting;
	}

	/** @param reached the last frame in which the card got to the wanted mark */
	static boolean isReached(int handed, int finished, int reached) {
		return handed - finished <= 0 || handed - reached <= 0;
	}

	private static void prepare() {
		var can = GL.getCapabilities();
		usable = can.OpenGL45 || can.GL_ARB_direct_state_access && can.GL_ARB_buffer_storage && can.GL_ARB_clear_buffer_object;
		if (usable) {
			int flags = GL30C.GL_MAP_READ_BIT | GL44C.GL_MAP_PERSISTENT_BIT | GL44C.GL_MAP_COHERENT_BIT;
			buffer = GL45C.glCreateBuffers();
			// In the memory of the processor, so looking does not cross the bus
			GL45C.glNamedBufferStorage(buffer, new int[2], flags | GL44C.GL_CLIENT_STORAGE_BIT);
			ByteBuffer mapped = GL45C.glMapNamedBufferRange(buffer, 0, 2 * Integer.BYTES, flags);
			usable = mapped != null;
			written = usable ? MemoryUtil.memAddress(mapped) : 0;
		}
	}
}
