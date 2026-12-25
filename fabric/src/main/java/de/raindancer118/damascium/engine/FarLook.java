package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/** How the player wants far terrain to look, as the numbers that look.glsl asks for. See docs/proof/horizon.md, 8. */
public final class FarLook {
	/** The three sizes of {@link #wave}. */
	public static final int WAVES = 3;

	/** The heights of the waves repeat after so many steps. */
	private static final int PERIOD = 256;
	private static final double[] BLOCKS_PER_STEP = {5, 13, 37};
	/** Where each size goes. Large waves are faster, as on a real sea. */
	private static final double[][] DIRECTIONS = {{0.8, 0.6}, {0.28, 0.96}, {0.96, -0.28}};
	private static final double[] BLOCKS_PER_SECOND = {1.1, 1.8, 3};
	private static final float[] STRENGTHS = {0.07F, 0.06F, 0.05F};
	/** A pause is not made up for afterwards. */
	private static final double LONGEST_STEP_SECONDS = 0.25;
	private static final double NANOS_PER_SECOND = 1e9;
	/** With less haze than that a shader pack would divide by almost nothing. */
	private static final double LEAST_HAZE = 0.01;
	private static final float MOST_WARMTH = 0.25F;
	/** So at 100 % a fourteenth of the color still comes through at the end, and five eighths half way there. */
	private static final float BEYOND_THE_END = 1.2F;

	/** For how many seconds the waves have moved, faster or slower as the player wants. */
	private static double moved;
	private static long movedAt;

	private FarLook() {}

	private static float share(int percent) {
		return percent / 100F;
	}

	/** @param to gets how bright, how colorful and how warm it is, and how many blocks away the chunks end */
	public static void grade(Settings settings, int chunksEnd, float[] to) {
		to[0] = share(settings.horizonBrightness);
		to[1] = share(settings.horizonColor);
		to[2] = share(settings.horizonWarmth) * MOST_WARMTH;
		to[3] = chunksEnd;
	}

	/** @param to gets how much more shines through water, and how much more it reflects */
	public static void water(Settings settings, float[] to) {
		to[0] = share(settings.horizonClearness);
		to[1] = share(settings.horizonReflections);
	}

	/**
	 * @param hasPack whether a shader pack draws the water
	 * @param size 0 to 2, from small to large
	 * @param seconds for how long they have moved
	 * @param to gets where the camera is in the waves of this size, how many of their steps a block is, and how strong they are
	 */
	static void wave(Settings settings, boolean hasPack, int size, double cameraX, double cameraZ, double seconds, float[] to) {
		double steps = 1 / (BLOCKS_PER_STEP[size] * share(settings.horizonWaveSize));
		double way = seconds * BLOCKS_PER_SECOND[size];
		to[0] = place((cameraX - way * DIRECTIONS[size][0]) * steps);
		to[1] = place((cameraZ - way * DIRECTIONS[size][1]) * steps);
		to[2] = (float) steps;
		int nearby = hasPack ? 100 : 0;
		to[3] = STRENGTHS[size] * share(settings.horizonWaves == Settings.LIKE_NEARBY ? nearby : settings.horizonWaves);
	}

	/** As {@link #wave(Settings, boolean, int, double, double, double, float[])}, for this moment. */
	public static void wave(Settings settings, boolean hasPack, int size, Vec3 camera, float[] to) {
		if (size == 0) {
			move(settings);
		}
		wave(settings, hasPack, size, camera.x, camera.z, moved, to);
	}

	private static float place(double steps) {
		return (float) (steps - PERIOD * Math.floor(steps / PERIOD));
	}

	private static void move(Settings settings) {
		long now = System.nanoTime();
		double seconds = Math.min((now - movedAt) / NANOS_PER_SECOND, LONGEST_STEP_SECONDS);
		movedAt = now;
		if (!Minecraft.getInstance().isPaused()) {
			moved += seconds * share(settings.horizonWaveSpeed);
		}
	}

	/** By how much farther a shader pack's own haze has to reach. */
	public static float hazeReach(Settings settings) {
		return (float) (1 / Math.max(share(settings.horizonHaze), LEAST_HAZE));
	}

	/** @return where the haze of a shader pack has to start in blocks, below 0 to leave that to the pack */
	public static float hazeStart(Settings settings) {
		return settings.horizonHazeStart * SectionPos.SECTION_SIZE;
	}

	// Without a shader pack, haze is what Minecraft calls fog. So whatever is drawn nearby has the same

	/** @return where that starts, in blocks */
	public static float fogStart(Settings settings, int chunksEnd) {
		return settings.horizonHazeStart == Settings.BEHIND_CHUNKS ? chunksEnd : hazeStart(settings);
	}

	/**
	 * @param reach where far terrain ends, in blocks
	 * @return where nothing can be seen through the haze any more, or {@link Details#NO_FOG} if there is none
	 */
	public static float fogEnd(Settings settings, float start, float reach) {
		boolean isHazy = settings.horizonHaze > 0 && start < reach;
		return isHazy ? start + (reach - start) * BEYOND_THE_END / share(settings.horizonHaze) : Details.NO_FOG;
	}

	/**
	 * Behind the haze, the fog at the end of the view hides where far terrain stops.
	 *
	 * @param fogEnd where the fog of this picture ends. If that is the end of far terrain, it is the same fog already
	 * @param to gets where it starts and where it ends
	 */
	static void edge(Settings settings, float fogEnd, float[] to) {
		float reach = settings.horizon * SectionPos.SECTION_SIZE;
		boolean isMissing = settings.fog && fogEnd != reach;
		to[0] = isMissing ? Details.usualFogStart(reach) * share(settings.fogStart) : Details.NO_FOG;
		to[1] = isMissing ? reach : 2 * Details.NO_FOG;
	}
}
