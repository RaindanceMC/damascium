package de.raindancer118.damascium.duel;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.function.LongConsumer;
import org.lwjgl.system.MemoryUtil;

/** How many quads of the opaque layers the engine draws in a picture. */
public final class DrawnQuads {
	/**
	 * As in frame.glsl: the first counter says something else, then come those of what was drawn before the look at the depth and after.
	 */
	private static final int COUNTERS = 7;
	private static final int COUNTER_BYTES = 128;
	/** As in SectionsInView. */
	private static final int COMMAND_BYTES = 20;
	private static final int OPAQUE = 2;

	/** What the processor told the graphics card to draw in this frame, -1 if it left that to the graphics card. */
	private static long listed;
	/** What the graphics card found last, null if it never looked. */
	private static GpuBuffer found;

	/** Blocks of quads beyond the render distance, in the picture that is being put together and in the last one. */
	private static int farBlocks;
	private static int lastFarBlocks;

	private DrawnQuads() {}

	public static void nextFrame() {
		listed = -1;
	}

	/** The processor wrote so many draws of a layer. */
	public static void list(int layer, long commands, int count) {
		if (layer < OPAQUE) {
			listed = Math.max(0, listed);
			for (int i = 0; i < count; i++) {
				listed += MemoryUtil.memGetInt(commands + (long) i * COMMAND_BYTES) / 6;
			}
		}
	}

	public static void addFar(int blocks) {
		farBlocks += blocks;
	}

	/** Everything far away is listed for this picture. */
	public static void endFar() {
		lastFarBlocks = farBlocks;
		farBlocks = 0;
	}

	/** @return how many blocks of quads beyond the render distance were in the last picture */
	static int far() {
		return lastFarBlocks;
	}

	/** The graphics card finds out in this frame what is hidden. */
	public static void find(GpuBuffer counts) {
		found = counts;
	}

	/**
	 * Right after a picture.
	 *
	 * @param then gets how many it were, or -1 if nobody knows
	 */
	static void read(LongConsumer then) {
		if (listed >= 0 || found == null) {
			then.accept(listed);
			return;
		}
		FromCard.read(found, COUNTERS * COUNTER_BYTES, numbers -> {
			long all = 0;
			for (int i = 1; i < COUNTERS; i++) {
				all += numbers[i * COUNTER_BYTES / Integer.BYTES];
			}
			then.accept(all);
		});
	}
}
