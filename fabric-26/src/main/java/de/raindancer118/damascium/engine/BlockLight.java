package de.raindancer118.damascium.engine;

import net.minecraft.core.BlockPos;
import org.joml.Vector3fc;

/** How much light and shade the quads of a block get, as Minecraft works it out. */
class BlockLight {
	protected static final int[] STEP = {-Region.SIZE * Region.SIZE, Region.SIZE * Region.SIZE, -Region.SIZE, Region.SIZE, -1, 1};

	/** Along x, y and z, as {@link PackedQuad#DIRECTIONS} has them. */
	private static final int[] FIRST_SIDES = {4, 0, 2};

	protected final QuadShading shades;
	/** The block at hand. */
	protected Region region;
	protected BlockTraits traits;
	protected BlockPos pos;
	protected int index;
	/** Which side the {@link QuadShading#corner corners} belong to, and whether to its outside. */
	private int cornersOf;

	BlockLight(QuadShading shades) {
		this.shades = shades;
	}

	void begin(Region region, BlockTraits traits, BlockPos pos, int index) {
		this.region = region;
		this.traits = traits;
		this.pos = pos;
		this.index = index;
		cornersOf = -1;
	}

	/** @param light at all corners */
	void flat(PackedQuad quad, int light) {
		shades.flat(region.shade(quad), light);
	}

	/**
	 * Changes from corner to corner.
	 * @param outside whether the light in front of the side counts
	 */
	void smooth(PackedQuad quad, boolean outside) {
		if (isNext(quad, outside)) {
			corners(quad.direction, outside);
		}
		shades.smooth(quad, region.shade(quad));
	}

	/** Reaches out of its block, where it is as light as around it, and each end is as bright as the sides it looks to. */
	void twig(PackedQuad quad) {
		int sky = 0;
		int block = 0;
		for (int step : STEP) {
			int near = (int) region.cell(index + step) & Region.LIGHT;
			sky = Math.max(sky, near & 0xFF0000);
			block = Math.max(block, near & 0xFF);
		}
		for (int corner = 0; corner < 4; corner++) {
			shades.set(corner, shadeTowards(quad.quad.position(corner)), sky | block);
		}
	}

	/** @return what the sides that a corner looks to have on average, seen from the middle of the block */
	private float shadeTowards(Vector3fc corner) {
		float sum = 0;
		float length = 0;
		for (int axis = 0; axis < 3; axis++) {
			float distance = corner.get(axis) - 0.5F;
			int side = FIRST_SIDES[axis] + (distance > 0 ? 1 : 0);
			sum += distance * distance * region.sideShade(side);
			length += distance * distance;
		}
		return sum / length;
	}

	/** @return whether the last quad got its light from somewhere else */
	protected final boolean isNext(PackedQuad quad, boolean outside) {
		int corners = quad.direction << 1 | (outside ? 1 : 0);
		boolean isNext = corners != cornersOf;
		cornersOf = corners;
		return isNext;
	}

	/** Light and shade at the four corners of a side, each the average of the four blocks that meet there. */
	private void corners(int side, boolean outside) {
		int middle = outside ? index + STEP[side] : index;
		int[] along = PackedQuad.ALONG[side];
		int a = middle + STEP[along[0]];
		int b = middle + STEP[along[1]];
		int c = middle + STEP[along[2]];
		int d = middle + STEP[along[3]];
		long cellA = region.cell(a);
		long cellB = region.cell(b);
		long cellC = region.cell(c);
		long cellD = region.cell(d);
		int further = STEP[side];
		boolean openA = (region.cell(a + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openB = (region.cell(b + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openC = (region.cell(c + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openD = (region.cell(d + further) & Region.LETS_LIGHT_BY) != 0;
		int front = index + STEP[side];
		int own = (int) region.cell(outside || !region.traits(front).blocksSight ? front : index) & Region.LIGHT;
		float ownShade = Region.shade(region.cell(middle));
		// Where the way is blocked it is always the first of the four, even for corners it does not touch
		corner(0, cellA, cellC, openA || openC ? region.cell(a + STEP[along[2]]) : cellA, own, ownShade);
		corner(1, cellA, cellD, openA || openD ? region.cell(a + STEP[along[3]]) : cellA, own, ownShade);
		corner(2, cellB, cellC, openB || openC ? region.cell(b + STEP[along[2]]) : cellA, own, ownShade);
		corner(3, cellB, cellD, openB || openD ? region.cell(b + STEP[along[3]]) : cellA, own, ownShade);
	}

	private void corner(int corner, long one, long two, long between, int own, float ownShade) {
		float shade = (Region.shade(two) + Region.shade(one) + Region.shade(between) + ownShade) * 0.25F;
		if (region.style.pack() != null) {
			shade = 1 - (1 - shade) * region.style.pack().occlusion();
		}
		shades.corner(corner, shade, (int) one & Region.LIGHT, (int) two & Region.LIGHT, (int) between & Region.LIGHT, own);
	}
}
