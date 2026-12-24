package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Finds liquids that show nothing. In an ocean that is nearly every block, and Minecraft works out all of them.
 *
 * <p>It draws the top unless the same liquid is above, and any other side unless the same liquid or a full block is there.
 */
final class HiddenLiquids {
	private static final int WATER = 1;
	private static final int LAVA = 2;
	private static final int FULL = 4;
	private static final int WATER_LANE = 0;
	private static final int LAVA_LANE = 21;
	private static final int FULL_LANE = 42;
	private static final long LANE = (1 << 21) - 1;

	private HiddenLiquids() {}

	/**
	 * What a block means for the liquid next to it.
	 * @param solid a full block that hides whatever is behind it
	 */
	static byte kind(BlockState state, boolean solid) {
		int kind = solid ? FULL : 0;
		var fluid = state.getFluidState().getType();
		boolean water = fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER;
		boolean lava = fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA;
		if ((water || lava) && !Additions.drawsItself(state, fluid)) {
			kind |= water ? WATER : LAVA;
		}
		return (byte) kind;
	}

	/** @return true if the liquid in the middle draws nothing. False if it may draw, or if it is none of Minecraft's */
	static boolean hidden(byte middle, byte below, byte above, byte north, byte south, byte west, byte east) {
		return (above & middle & (WATER | LAVA)) != 0 && closes(middle, below) && closes(middle, north) && closes(middle, south)
				&& closes(middle, west) && closes(middle, east);
	}

	/** @return true if the liquid draws nothing towards this neighbour, unless that is above */
	static boolean closes(byte liquid, byte neighbour) {
		return (neighbour & (liquid & (WATER | LAVA) | FULL)) != 0;
	}

	/** @return true if the block is a liquid that {@link #hidden} knows about */
	static boolean isKnown(byte kind) {
		return (kind & (WATER | LAVA)) != 0;
	}

	/** @return the same bits further apart, so that those of a whole row fit into one number */
	static long lanes(byte kind) {
		return kind & WATER | (long) (kind & LAVA) >> 1 << LAVA_LANE | (long) (kind & FULL) >> 2 << FULL_LANE;
	}

	/**
	 * The question above for a row of blocks along x. The lanes of each block are shifted by one more bit.
	 * @return one bit per block
	 */
	static long hidden(long middle, long below, long above, long north, long south) {
		return hidden(WATER_LANE, middle, below, above, north, south) | hidden(LAVA_LANE, middle, below, above, north, south);
	}

	private static long hidden(int lane, long middle, long below, long above, long north, long south) {
		long closed = closed(lane, middle);
		return middle >>> lane & above >>> lane & closed(lane, below) & closed(lane, north) & closed(lane, south) & closed << 1
				& closed >>> 1 & LANE;
	}

	private static long closed(int lane, long row) {
		return (row >>> lane | row >>> FULL_LANE) & LANE;
	}
}
