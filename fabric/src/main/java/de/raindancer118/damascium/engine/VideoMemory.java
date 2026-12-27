package de.raindancer118.damascium.engine;

import java.util.function.LongPredicate;
import org.lwjgl.opengl.ATIMeminfo;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.NVXGPUMemoryInfo;

/**
 * Whether there is room left on the graphics card, as far as its driver tells. Past the end it would move things to and fro for every
 * frame.
 */
public final class VideoMemory {
	/** With so few chunks no card should be full. */
	static final int ENOUGH = 8;
	private static final int MOST_ERRORS = 16;
	private static final long KILOBYTE = 1024;
	private static final long GIGABYTE = 1L << 30;

	/** Null until somebody asks. */
	private static Boolean isCard;

	private VideoMemory() {}

	private static boolean isCard() {
		if (isCard == null) {
			isCard = isCard(GL11C.glGetString(GL11C.GL_RENDERER));
		}
		return isCard;
	}

	/** If the processor draws, Mesa up to 26.2 does not fill in its answers, so they are whatever was in that memory before. */
	static boolean isCard(String renderer) {
		return !renderer.contains("llvmpipe") && !renderer.contains("softpipe");
	}

	/** @return in bytes, 0 if nobody knows */
	private static long all() {
		return isCard() && GL.getCapabilities().GL_NVX_gpu_memory_info
				? KILOBYTE * GL11C.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX)
				: 0;
	}

	/** @return in bytes. If nobody knows, there is always enough */
	private static long free() {
		if (!isCard()) {
			return Long.MAX_VALUE;
		}
		if (GL.getCapabilities().GL_NVX_gpu_memory_info) {
			return KILOBYTE * GL11C.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX);
		}
		if (GL.getCapabilities().GL_ATI_meminfo) {
			int[] kilobytes = new int[4];
			GL11C.glGetIntegerv(ATIMeminfo.GL_VBO_FREE_MEMORY_ATI, kilobytes);
			return KILOBYTE * kilobytes[0];
		}
		return Long.MAX_VALUE;
	}

	/** @return how much all programs together have left of the card, in bytes. If nobody knows, there is always enough */
	public static long left() {
		return left(all(), free());
	}

	/** Cards inside of a processor only tell about the part that is set aside for them, and that is always full. */
	static long left(long all, long free) {
		return all <= GIGABYTE ? Long.MAX_VALUE : free;
	}

	/** @return whether something before this needed more memory than there is. The driver has to catch up first, so this is slow */
	static boolean ranOut() {
		boolean ranOut = false;
		// Without a limit this would never end once the driver is gone
		for (int i = 0; i < MOST_ERRORS; i++) {
			int error = GL11C.glGetError();
			if (error == GL11C.GL_NO_ERROR) {
				break;
			}
			ranOut |= error == GL11C.GL_OUT_OF_MEMORY;
		}
		return ranOut;
	}

	/** Whether so many bytes leave half of the card for the rest of the game. Nobody can wait for pictures that do not fit. */
	public static boolean isLargeEnough(long bytes) {
		return isLargeEnough(bytes, all());
	}

	/** Cards inside of a processor only tell about the part that is set aside for them, they take ordinary memory as well. */
	static boolean isLargeEnough(long bytes, long all) {
		return all <= GIGABYTE || bytes < all / 2;
	}

	/**
	 * @param used what the terrain takes already.
	 * @return whether it may take some more
	 */
	static boolean hasRoom(long used) {
		return used < GIGABYTE || hasRoom(used, all(), free());
	}

	/**
	 * Up to half of the card nobody asks. If other programs have the rest, {@link Buffer} goes on in the memory of the computer. Beyond
	 * that a 16th stays free for pictures and shadows. With a gigabyte or less it is a card inside of a processor, which also takes
	 * ordinary memory and only tells about the part set aside for it.
	 */
	static boolean hasRoom(long used, long all, long free) {
		return all > 0 && (all <= GIGABYTE || used < all / 2) || free > Math.max(all / 16, GIGABYTE / 4);
	}

	/**
	 * @param radius up to how many chunks away everything fitted.
	 * @return how many to try after {@code distance} was too much, which has to be more than {@link #ENOUGH}
	 */
	static int fewer(int distance, int radius) {
		return Math.clamp(radius - 1, ENOUGH, Math.max(ENOUGH, distance * 7 / 8));
	}

	/**
	 * @param works whether the driver makes a buffer that large. Mesa makes none beyond four gigabytes.
	 * @return the most of what is wanted that works
	 */
	static long reservable(long wanted, LongPredicate works) {
		for (long size : new long[] {wanted, 4 * GIGABYTE - (1 << 24)}) {
			if (size <= wanted && works.test(size)) {
				return size;
			}
		}
		return Math.min(wanted, 2 * GIGABYTE);
	}
}
