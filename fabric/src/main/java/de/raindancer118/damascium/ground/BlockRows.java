package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.sharing.SharedContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Writes many equal blocks at once, straight into the numbers of a section. Only for blocks that are neither air nor tick or flow, because
 * the counts of the section are not computed anew. Theorem 7 of docs/proof/ground.md.
 */
final class BlockRows {
	/** With up to 16 kinds of blocks in a section, a block has 4 bits, and a row of 16 blocks along x shares one number. */
	private static final int BITS = 4;
	/** The number 1 in each of the 16 places. */
	private static final long ONES = 0x1111111111111111L;

	private BlockRows() {}

	/**
	 * Fills a square at one height, in which there was nothing but air before.
	 *
	 * @param x of the first corner, like the others within the section
	 * @param width of the square, at most 16
	 */
	static void fillSquare(LevelChunkSection section, int x, int y, int z, int width, BlockState state) {
		var states = section.getStates();
		SharedContainer.ensureOwned(states);
		// Has to come first, because it may put a larger storage into the place of the current one
		int id = states.data.palette().idFor(state);
		var storage = states.data.storage();
		if (storage.getBits() == BITS) {
			var rows = storage.getRaw();
			long mask = -1L >>> 64 - BITS * width;
			long blocks = (ONES & mask) * id << BITS * x;
			for (int i = 0; i < width; i++) {
				int row = y << 4 | z + i;
				rows[row] = rows[row] & ~(mask << BITS * x) | blocks;
			}
		} else {
			for (int i = 0; i < width * width; i++) {
				storage.set((y << 4 | z + i / width) << 4 | x + i % width, id);
			}
		}
		section.nonEmptyBlockCount += width * width;
	}

	/**
	 * Replaces a block in whole layers of a section.
	 *
	 * @param from the lowest layer
	 * @param to the first one above
	 * @param oldState has to be solid like the new one, see {@link BelowSurface#isSolid}
	 */
	static void replace(LevelChunkSection section, int from, int to, BlockState oldState, BlockState newState) {
		var states = section.getStates();
		if (section.hasOnlyAir() || !states.data.palette().maybeHas(state -> state == oldState)) {
			return;
		}
		SharedContainer.ensureOwned(states);
		int newId = states.data.palette().idFor(newState);
		var data = states.data;
		replace(data.storage().getRaw(), data.storage().getBits(), from << 8, to << 8, data.palette().idFor(oldState), newId);
	}

	/**
	 * Replaces a value in packed numbers, all places of a {@code long} at once.
	 *
	 * @param bits of each value
	 * @param from index of the first value
	 * @param to index behind the last one
	 */
	static void replace(long[] numbers, int bits, int from, int to, int oldValue, int newValue) {
		int perLong = 64 / bits;
		long ones = 0;
		for (int i = 0; i < perLong; i++) {
			ones |= 1L << i * bits;
		}
		long highBits = ones << bits - 1;
		long lowBits = ones * ((1L << bits - 1) - 1);
		for (int i = from / perLong; i * perLong < to; i++) {
			// Zero in every place with the old value. Adding the low bits then leaves the high bit unset only there
			long difference = numbers[i] ^ ones * oldValue;
			long matches = ~((difference & lowBits) + lowBits | difference) & highBits;
			int first = Math.max(from - i * perLong, 0);
			int count = Math.min(to - i * perLong, perLong) - first;
			matches &= -1L >>> 64 - count * bits << first * bits;
			long matchMask = matches - (matches >>> bits - 1) | matches;
			numbers[i] ^= matchMask & ones * (oldValue ^ newValue);
		}
	}
}
