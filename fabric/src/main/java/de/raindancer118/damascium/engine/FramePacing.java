package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import org.lwjgl.opengl.GL32C;

/**
 * Lets only one finished frame wait for the graphics card instead of the three that drivers take in, so what is on the screen follows the
 * mouse sooner. If the card has much more to do than the processor, not even that one is begun before it is needed. Lemmas 12 and 36 say
 * why that costs no frames.
 */
public final class FramePacing {
	/** So many frames wait for the card at most, whatever {@link Lateness} says. */
	private static final int MOST_WAITING = 3;
	/** Longer than a nap can be late. */
	private static final long SPIN_NANOS = 150_000;
	/** A card that hangs, or a driver that keeps its writes to itself, must not stop the game. */
	private static final long PATIENCE_NANOS = 200_000_000;

	private static final int LONG_NANOS = 4_000_000;

	public static boolean on = true;

	private static Boolean usable;
	/** The number of the last frame that the card has got through, null if it cannot tell. */
	private static GpuCounter ends;
	/** The last one that was handed over. */
	private static long frame;
	/** Behind the wanted mark of this frame, or 0 if it has none. */
	private static long reached;
	private static final Lateness LATENESS = new Lateness();
	private static final FrameStart REST = new FrameStart();
	private static final GpuTimestamps STAMPS = new GpuTimestamps();
	private static final GpuWait NAPS = new GpuWait();
	private static int marks;
	private static int wanted = FrameStart.NONE;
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
			// The number of a counter could be there before the card is done with what is in front of it
			reached = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		}
	}

	/** Last command of a frame, before the buffers are swapped. */
	public static void handOver() {
		if (usable == null) {
			ends = GpuCounter.create();
			usable = ends != null;
		}
		if (usable) {
			long now = System.nanoTime();
			REST.prepared(now - begun);
			LATENESS.frame(isCardWaiting(), now);
			STAMPS.end(REST);
			ends.note(++frame);
		}
		GpuClock.write();
	}

	/** @param number of one of the last frames */
	private static boolean isDone(long number) {
		return number <= 0 || ends.isAt(number);
	}

	/** @return true if the card has nothing left to do, so the time it takes for this frame does not matter yet */
	static boolean isCardWaiting() {
		return usable != null && usable && isDone(frame);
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
		if (reached != 0) {
			GL32C.glDeleteSync(reached);
			reached = 0;
		}
		wanted = decides && LATENESS.waiting() == 1 ? REST.mark() : FrameStart.NONE;
	}

	private static void await() {
		long start = System.nanoTime();
		long waited = 0;
		try {
			while (!mayStart()) {
				if (waited < SPIN_NANOS && NAPS.isShort()) {
					Thread.onSpinWait();
				} else if (waited < PATIENCE_NANOS) {
					// Finer than parkNanos on Windows
					Thread.sleep(0, NAPS.next(waited));
				} else {
					// One before all that may wait. If the card has not even noted that one, it never does
					usable = isDone(frame - MOST_WAITING);
					return;
				}
				waited = System.nanoTime() - start;
			}
			NAPS.over(waited);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	private static boolean mayStart() {
		return reached != 0 ? isDone(frame) || GL32C.glClientWaitSync(reached, 0, 0) != GL32C.GL_TIMEOUT_EXPIRED
				: isDone(frame - LATENESS.waiting());
	}
}
