package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.sharing.SharedContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Writes many equal blocks at once. */
final class BlockRows {
	/** With up to 16 kinds of blocks in a section, 16 blocks in a row along x share one number. */
	private static final int BITS = 4;
	private static final long EACH = 0x1111111111111111L;

	private BlockRows() {
	}

	/**
	 * Only where there was nothing before.
	 *
	 * @param width of a square of blocks at the same height
	 * @param state not air, and nothing that ticks or flows
	 */
	static void set(LevelChunkSection section, int x, int y, int z, int width, BlockState state) {
		var states = section.getStates();
		SharedContainer.own(states);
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

	/**
	 * Whole layers of a section.
	 *
	 * @param from the lowest one
	 * @param to the first one above
	 * @param old and state are both solid, see {@link BelowSurface#isSolid}
	 */
	static void replace(LevelChunkSection section, int from, int to, BlockState old, BlockState state) {
		var states = section.getStates();
		if (section.hasOnlyAir() || !states.data.palette().maybeHas(any -> any == old)) {
			return;
		}
		SharedContainer.own(states);
		int id = states.data.palette().idFor(state);
		var data = states.data;
		replace(data.storage().getRaw(), data.storage().getBits(), from << 8, to << 8, data.palette().idFor(old), id);
	}

	/** Every {@code old} from one index up to the other becomes {@code id}. */
	static void replace(long[] numbers, int bits, int from, int to, int old, int id) {
		int each = 64 / bits;
		long ones = 0;
		for (int i = 0; i < each; i++) {
			ones |= 1L << i * bits;
		}
		long highest = ones << bits - 1;
		long others = ones * ((1L << bits - 1) - 1);
		for (int at = from / each; at * each < to; at++) {
			long apart = numbers[at] ^ ones * old;
			long equal = ~((apart & others) + others | apart) & highest;
			int first = Math.max(from - at * each, 0);
			int count = Math.min(to - at * each, each) - first;
			equal &= -1L >>> 64 - count * bits << first * bits;
			numbers[at] ^= (equal - (equal >>> bits - 1) | equal) & ones * (old ^ id);
		}
	}
}
