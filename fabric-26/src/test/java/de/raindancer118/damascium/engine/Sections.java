package de.raindancer118.damascium.engine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

/** What tests need to know about sections and differs from version to version. */
final class Sections {
	/** How many methods there are to change a single block. */
	static final int WAYS = 5;
	/** How many biomes there are along each side. */
	static final int BIOMES = 16;
	private static final Strategy<BlockState> STRATEGY = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);

	private Sections() {}

	static PalettedContainer<BlockState> of(BlockState state) {
		return new PalettedContainer<>(state, STRATEGY);
	}

	static void change(PalettedContainer<BlockState> section, int way, int at, BlockState state) {
		int x = at & 15;
		int y = at >> 8;
		int z = at >> 4 & 15;
		switch (way) {
			case 0 -> section.set(x, y, z, state);
			case 1 -> section.getAndSet(x, y, z, state);
			case 2 -> section.getAndSetUnchecked(x, y, z, state);
			case 3 -> section.setUnchecked(x, y, z, state);
			default -> section.fillUnchecked(x, y, z, x, y, z, state);
		}
	}
}
