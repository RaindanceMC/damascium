package de.raindancer118.damascium.ground;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Writes many equal blocks at once. */
final class Rows {
	/** With up to 16 kinds of blocks in a section, 16 blocks in a row along x share one number. */
	private static final int BITS = 4;
	private static final long EACH = 0x1111111111111111L;

	private Rows() {
	}

	/**
	 * Only where there was nothing before.
	 *
	 * @param width of a square of blocks at the same height
	 * @param state not air, and nothing that ticks or flows
	 */
	static void set(LevelChunkSection section, int x, int y, int z, int width, BlockState state) {
		var states = section.getStates();
		// Makes room if there is none yet, so the storage may be a new one afterwards
		int id = states.data.palette().idFor(state);
		var storage = states.data.storage();
		if (storage.getBits() == BITS) {
			var rows = storage.getRaw();
			long all = -1L >>> 64 - BITS * width;
			long blocks = (EACH & all) * id << BITS * x;
			for (int i = 0; i < width; i++) {
				int row = y << 4 | z + i;
				rows[row] = rows[row] & ~(all << BITS * x) | blocks;
			}
		} else {
			for (int i = 0; i < width * width; i++) {
				storage.set((y << 4 | z + i / width) << 4 | x + i % width, id);
			}
		}
		section.nonEmptyBlockCount += width * width;
	}
}
