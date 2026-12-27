package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Version;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;

/** A quad of a model in the format of the graphics card, as if its block was at the origin. Kept in the quad itself. */
public final class PackedQuad {
	public interface Holder {
		PackedQuad damascium$baked();

		void damascium$baked(PackedQuad baked);
	}

	static final Direction[] DIRECTIONS = Direction.values();
	/** The directions along each side, in Minecraft's order. It matters where two of them are blocked. */
	static final int[][] ALONG = {{4, 5, 2, 3}, {5, 4, 2, 3}, {1, 0, 5, 4}, {4, 5, 0, 1}, {1, 0, 2, 3}, {0, 1, 2, 3}};
	/** The same sides in the order of {@link Quads}. */
	private static final int[] SIDES = {Quads.DOWN, Quads.UP, Quads.NORTH, Quads.SOUTH, Quads.WEST, Quads.EAST};
	/** At which corner of the side each corner of a quad lies, by the order all models follow. */
	private static final int[][] CORNERS = new int[6][4];
	/** Minus the one step that boxes are rounded up by. */
	private static final float FURTHEST = 9 - 1 / 32F;
	private static final float EDGE = 1.0E-4F;
	private static final float OTHER_EDGE = 0.9999F;

	static {
		for (int side = 0; side < 6; side++) {
			for (int i = 0; i < 4; i++) {
				var info = FaceInfo.fromFacing(DIRECTIONS[side]).getVertexInfo(i);
				var extents = new FaceInfo.Extent[] {info.xFace(), info.yFace(), info.zFace()};
				CORNERS[side][i] = (isAt(extents, ALONG[side][0]) ? 0 : 2) + (isAt(extents, ALONG[side][2]) ? 0 : 1);
			}
		}
	}

	final BakedQuad quad;
	final int layer;
	/** Which of the block's colours it gets, -1 for none. */
	final int tint;
	/** The side that decides how bright it is. */
	final int shade;
	/** How much light it gives itself. */
	final int emission;
	/** Without light and colour. */
	final int[] corners = new int[Quads.INTS];
	/** Does not reach so far that moving it could leave the range of the format. */
	final boolean movable;
	/** The side it can be seen from, see {@link Quads#side}. */
	final int side;
	final int low;
	final int high;
	/** The side it gets its light from. */
	final int direction;
	/** Parallel to that side. */
	final boolean level;
	final boolean onSide;
	/** Fills a side of the block completely and can be seen from there. Its texture may still have holes. */
	final boolean whole;
	/** Parallel to the side it gets its light from, with each corner exactly above the one of that side it belongs to. */
	final boolean isSide;
	/** Which corner of the side each of its own gets the light of. */
	final int[] corner;
	/** Or how much of the light at each corner, if it is smaller than the side. Otherwise null. */
	final float[] weights;

	private PackedQuad(BakedQuad quad) {
		this.quad = quad;
		layer = BlockModels.layer(quad);
		tint = BlockModels.tint(quad);
		direction = quad.direction().ordinal();
		shade = Version.brightAs(quad).ordinal();
		emission = BlockModels.emission(quad);
		float[] least = {32, 32, 32};
		float[] most = {-32, -32, -32};
		boolean fits = true;
		for (int i = 0; i < 4; i++) {
			var position = quad.position(i);
			for (int axis = 0; axis < 3; axis++) {
				float at = position.get(axis);
				fits &= at >= -8 && at < FURTHEST;
				least[axis] = Math.min(least[axis], at);
				most[axis] = Math.max(most[axis], at);
			}
			write(corners, quad, i, 0, 0, 0);
		}
		movable = fits;
		side = Quads.side(corners, 0);
		low = Quads.low(corners, 0);
		high = Quads.high(corners, 0);
		int across = axis(direction);
		level = least[across] == most[across];
		onSide = level && ((direction & 1) == 0 ? least[across] < EDGE : most[across] > OTHER_EDGE);
		corner = CORNERS[direction];
		boolean partial = false;
		for (int axis = 0; axis < 3; axis++) {
			partial |= axis != across && (least[axis] >= EDGE || most[axis] <= OTHER_EDGE);
		}
		weights = partial ? weights(least, most) : null;
		whole = onSide && fillsSquare(across) && side == SIDES[direction];
		isSide = level && isSide();
	}

	static PackedQuad of(BakedQuad quad) {
		var known = ((Holder) (Object) quad).damascium$baked();
		if (known == null) {
			known = new PackedQuad(quad);
			((Holder) (Object) quad).damascium$baked(known);
		}
		return known;
	}

	/** One corner without light and colour. */
	static void write(int[] to, BakedQuad quad, int corner, float x, float y, float z) {
		var position = quad.position(corner);
		long uv = quad.packedUV(corner);
		Quads.corner(to, corner * Quads.CORNER_INTS, x + position.x(), y + position.y(), z + position.z(), 0, UVPair.unpackU(uv),
				UVPair.unpackV(uv), 0);
	}

	private static int axis(int direction) {
		return direction < 2 ? 1 : direction < 4 ? 2 : 0;
	}

	private static boolean isAt(FaceInfo.Extent[] corner, int direction) {
		boolean far = corner[axis(direction)].ordinal() >= FaceInfo.Extent.MAX_X.ordinal();
		return far == ((direction & 1) == 1);
	}

	/** Light changes evenly between the corners of the block. Minecraft looks at the box around the quad for this, not at the quad. */
	private float[] weights(float[] least, float[] most) {
		int[] along = ALONG[direction];
		float[] weights = new float[16];
		for (int i = 0; i < 4; i++) {
			boolean atA = corner[i] < 2;
			boolean atC = (corner[i] & 1) == 0;
			for (int to = 0; to < 4; to++) {
				weights[4 * i + to] = towards(least, most, along[to < 2 ? 0 : 1], atA == to < 2)
						* towards(least, most, along[2 + (to & 1)], atC == ((to & 1) == 0));
			}
		}
		return weights;
	}

	/** @param near whether the corner in question is on that end of the box */
	private static float towards(float[] least, float[] most, int direction, boolean near) {
		boolean positive = (direction & 1) == 1;
		float position = (positive == near ? most : least)[axis(direction)];
		return positive ? position : 1 - position;
	}

	private boolean isSide() {
		int[] along = ALONG[direction];
		for (int i = 0; i < 4; i++) {
			var position = quad.position(i);
			if (position.get(axis(along[0])) != (isPositive(along[0]) == corner[i] < 2 ? 1 : 0)
					|| position.get(axis(along[2])) != (isPositive(along[2]) == ((corner[i] & 1) == 0) ? 1 : 0)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isPositive(int direction) {
		return (direction & 1) == 1;
	}

	/** @return whether its corners are the four corners of the side, exactly */
	private boolean fillsSquare(int across) {
		int seen = 0;
		for (int i = 0; i < 4; i++) {
			int number = 0;
			for (int axis = 0; axis < 3; axis++) {
				float at = quad.position(i).get(axis);
				if (axis != across) {
					if (at != 0 && at != 1) {
						return false;
					}
					number = number << 1 | (int) at;
				}
			}
			seen |= 1 << number;
		}
		return seen == 0b1111;
	}
}
