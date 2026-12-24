package de.raindancer118.damascium.horizon;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The blocks that lie on others, see {@link Substance#COVER}. The first one is number 1. Tiles in memory keep the numbers, so they stay the
 * same for as long as the game runs.
 */
final class Covers {
	private static final List<BlockState> ALL = new CopyOnWriteArrayList<>();

	private Covers() {}

	/** @return the number of a cover for {@link Run}, or 0 if there are too many */
	static int number(int state) {
		var cover = Block.stateById(state);
		int number = ALL.indexOf(cover) + 1;
		return number > 0 ? number : add(cover);
	}

	private static synchronized int add(BlockState cover) {
		int number = ALL.indexOf(cover) + 1;
		if (number > 0 || ALL.size() == Run.MOST_COVERS) {
			return number;
		}
		ALL.add(cover);
		return ALL.size();
	}

	/** @param number from 1 on */
	static int state(int number) {
		return Block.getId(ALL.get(number - 1));
	}
}
