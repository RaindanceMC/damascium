package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.renderer.block.model.BakedQuad;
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
	/** Minus the one step that boxes are rounded up by. */
	private static final float FURTHEST = 9 - 1 / 32F;
	private static final float EDGE = 1.0E-4F;

	final BakedQuad quad;
	/** Which of the block's colours it gets, -1 for none. */
	final int tint;
	/** Darker or brighter depending on the side. */
	final boolean shaded;
	/** Wants the same light at all corners. */
	final boolean flat;
	/** False if there is more to it than light and colour from outside. */
	final boolean plain;
	/** Without light, and with the colour of the model. */
	final int[] corners = new int[Quads.INTS];
	/** Plain, and does not reach so far that moving it could leave the range of the format. */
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
	/** Without holes the alpha test never drops a pixel, and without the test the GPU can skip hidden pixels early. */
	final boolean opaque;
	/** Covers a side of the block completely and can be seen from there. */
	final boolean whole;
	/** For each corner how much of the light at the four corners of the block it gets. */
	final float[] weights = new float[16];
	/** Which corner of the block each one is, null if some lie in between. */
	final int[] same;

	private PackedQuad(BakedQuad quad) {
		this.quad = quad;
		tint = quad.getTintIndex();
		shaded = quad.isShade();
		flat = Additions.isFlat(quad);
		plain = !Additions.isSpecial(quad);
		int[] data = quad.getVertices();
		direction = quad.getDirection().ordinal();
		boolean fits = plain;
		int[] along = ALONG[direction];
		int[] corner = new int[4];
		boolean exact = true;
		for (int i = 0; i < 4; i++) {
			int at = i * 8;
			for (int axis = 0; axis < 3; axis++) {
				float position = Float.intBitsToFloat(data[at + axis]);
				fits &= position >= -8 && position < FURTHEST;
			}
			Quads.corner(corners, i * Quads.CORNER_INTS, Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]),
					Float.intBitsToFloat(data[at + 2]), data[at + 3], Float.intBitsToFloat(data[at + 4]),
					Float.intBitsToFloat(data[at + 5]), 0);
			float toA = towards(data, at, along[0]);
			float toC = towards(data, at, along[2]);
			weights[at / 2] = toA * toC;
			weights[at / 2 + 1] = toA * (1 - toC);
			weights[at / 2 + 2] = (1 - toA) * toC;
			weights[at / 2 + 3] = (1 - toA) * (1 - toC);
			exact &= (toA == 0 || toA == 1) && (toC == 0 || toC == 1);
			corner[i] = (toA == 1 ? 0 : 2) + (toC == 1 ? 0 : 1);
		}
		same = exact ? corner : null;
		movable = fits;
		side = Quads.side(corners, 0);
		low = Quads.low(corners, 0);
		high = Quads.high(corners, 0);
		int axis = quad.getDirection().getAxis().ordinal();
		float depth = Float.intBitsToFloat(data[axis]);
		level = depth == Float.intBitsToFloat(data[8 + axis]) && depth == Float.intBitsToFloat(data[16 + axis])
				&& depth == Float.intBitsToFloat(data[24 + axis]);
		onSide = level && ((direction & 1) == 0 ? depth < EDGE : depth > 1 - EDGE);
		opaque = SpriteOpacity.isOpaque(quad.getSprite());
		whole = opaque && onSide && exact && (1 << corner[0] | 1 << corner[1] | 1 << corner[2] | 1 << corner[3]) == 15
				&& side == SIDES[direction];
	}

	static PackedQuad of(BakedQuad quad) {
		var known = ((Holder) quad).damascium$baked();
		if (known == null) {
			known = new PackedQuad(quad);
			((Holder) quad).damascium$baked(known);
		}
		return known;
	}

	private static float towards(int[] data, int at, int direction) {
		int axis = direction < 2 ? 1 : direction < 4 ? 2 : 0;
		float position = Math.clamp(Float.intBitsToFloat(data[at + axis]), 0, 1);
		return (direction & 1) == 1 ? position : 1 - position;
	}
}
