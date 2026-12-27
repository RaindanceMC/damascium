package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

/**
 * Finds out in which directions sections reach the place where terrain ends, and how far up and down. The wall of {@link NearEdge} only has
 * to stand there. See docs/proof/horizon.md, 6. What edge.csh does for others the processor does here, because it knows all boxes.
 */
final class EdgeSlices {
	/** As in slices.glsl, like {@link #STEPS}. */
	static final int COUNT = 128;
	static final int BYTES = 2 * COUNT * Integer.BYTES;
	static final float PER_TURN = (float) (COUNT / (2 * Math.PI));
	/** In which slopes are counted. */
	static final float STEPS = 1024;
	/** For what a shader pack moves, and for the eye, which is not quite where the camera is. */
	private static final float SPARE = 2;

	/** The lowest slope of each slice and then the highest ones. */
	final int[] slopes = new int[2 * COUNT];
	private float begin;
	private float sea;

	/**
	 * Forgets what it knew.
	 *
	 * @param begin how many blocks away the first pixels end
	 * @param sea how high above the camera its surface lies
	 */
	void clear(float begin, float sea) {
		this.begin = begin;
		this.sea = sea;
		Arrays.fill(slopes, 0, COUNT, Integer.MAX_VALUE);
		Arrays.fill(slopes, COUNT, 2 * COUNT, Integer.MIN_VALUE);
	}

	void add(DrawTable table, int[] ids, Vec3 camera) {
		for (int id : ids) {
			int low = table.low(id);
			int high = table.high(id);
			float x = (float) (table.x(id) - camera.x) - 8;
			float y = (float) (table.y(id) - camera.y) - 8;
			float z = (float) (table.z(id) - camera.z) - 8;
			add(x + (low & 0xFF) / 4F, y + (low >> 8 & 0xFF) / 4F, z + (low >> 16 & 0xFF) / 4F,
					x + (high & 0xFF) / 4F, y + (high >> 8 & 0xFF) / 4F, z + (high >> 16 & 0xFF) / 4F);
		}
	}

	/** Adds a box, whose places are counted from the camera. */
	void add(float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		lowX -= SPARE;
		lowY -= SPARE;
		lowZ -= SPARE;
		highX += SPARE;
		highY += SPARE;
		highZ += SPARE;
		float farthest = length(Math.max(Math.abs(lowX), Math.abs(highX)), Math.max(Math.abs(lowZ), Math.abs(highZ)));
		if (farthest < begin) {
			return;
		}
		float besideX = Math.max(Math.max(lowX, -highX), 0);
		float besideZ = Math.max(Math.max(lowZ, -highZ), 0);
		float nearest = Math.max(length(besideX, besideZ), begin);
		float down = lowY / (lowY < 0 ? nearest : farthest);
		float up = highY / (highY > 0 ? nearest : farthest);
		if (sea < 0) {
			// Whoever looks further down sees water before anything ends
			down = Math.max(down, (sea - SPARE) / begin);
		}
		if (up < down) {
			return;
		}
		int first = 0;
		int last = COUNT - 1;
		if (besideX > 0 || besideZ > 0) {
			float middleX = 0.5F * (lowX + highX);
			float middleZ = 0.5F * (lowZ + highZ);
			double wide = Math.max(Math.max(turn(middleX, middleZ, lowX, lowZ), turn(middleX, middleZ, highX, lowZ)),
					Math.max(turn(middleX, middleZ, lowX, highZ), turn(middleX, middleZ, highX, highZ)));
			double turn = Math.atan2(middleZ, middleX);
			first = (int) Math.floor((turn - wide) * PER_TURN);
			last = (int) Math.floor((turn + wide) * PER_TURN);
		}
		int lowest = (int) Math.floor(down * STEPS);
		int highest = (int) Math.ceil(up * STEPS);
		for (int i = first; i <= last; i++) {
			int slice = i & COUNT - 1;
			slopes[slice] = Math.min(slopes[slice], lowest);
			slopes[COUNT + slice] = Math.max(slopes[COUNT + slice], highest);
		}
	}

	/** @return the angle between two directions */
	private static double turn(float x, float z, float toX, float toZ) {
		return Math.abs(Math.atan2(x * toZ - z * toX, x * toX + z * toZ));
	}

	private static float length(float x, float z) {
		return (float) Math.sqrt(x * x + z * z);
	}
}
