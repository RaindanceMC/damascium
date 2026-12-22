package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Finds liquids that show nothing. In an ocean that is nearly every block, and Minecraft works out all of them.
 *
 * <p>It draws the top unless the same liquid is above, and any other side unless the same liquid or a full block is there.
 */
final class Liquids {
	private static final int WATER = 1;
	private static final int LAVA = 2;
	private static final int FULL = 4;

	private Liquids() {
	}

	/** What a block means for the liquid next to it. @param solid a full block that hides whatever is behind it */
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
		int same = middle & (WATER | LAVA);
		int closed = same | FULL;
		return (above & same) != 0 && (below & closed) != 0 && (north & closed) != 0 && (south & closed) != 0 && (west & closed) != 0 && (east & closed) != 0;
	}
}
