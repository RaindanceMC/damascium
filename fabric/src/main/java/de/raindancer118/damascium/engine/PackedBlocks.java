package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.sharing.SharedContainer;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * The blocks of one section the way Minecraft stores them: small numbers, and a list of what they stand for. A copy for a worker consists
 * of just these two, and shares the numbers with the section until that changes.
 */
final class PackedBlocks {
	/** A section has no more blocks. Whoever offers more kinds means those of the whole game, and they never change. */
	private static final int MOST_KINDS = 4096;

	/** What all blocks are, or null. Then nothing else matters. */
	final BlockState only;
	/** What the numbers stand for, null if there are too many. */
	private final BlockState[] states;
	private final Palette<BlockState> all;
	private final long[] words;
	private final int bits;
	private final int perWord;
	/** 2^20 / perWord, rounded up. Exact for all places in a section. */
	private final int inverse;

	private PackedBlocks(PalettedContainer.Data<BlockState> data, boolean copy) {
		var palette = data.palette();
		var storage = data.storage();
		bits = storage.getBits();
		if (bits == 0) {
			only = palette.valueFor(0);
			states = null;
			all = null;
			words = null;
			perWord = 0;
			inverse = 0;
			return;
		}
		only = null;
		perWord = 64 / bits;
		inverse = ((1 << 20) + perWord - 1) / perWord;
		words = words(storage, copy);
		int size = palette.getSize();
		all = size > MOST_KINDS ? palette : null;
		states = size > MOST_KINDS ? null : new BlockState[size];
		for (int i = 0; states != null && i < size; i++) {
			states[i] = palette.valueFor(i);
		}
	}

	private static long[] words(BitStorage storage, boolean copy) {
		if (storage.getClass() == SimpleBitStorage.class) {
			return copy ? storage.getRaw().clone() : storage.getRaw();
		}
		// Another mod's may be arranged in any way
		int[] numbers = new int[storage.getSize()];
		storage.unpack(numbers);
		return new SimpleBitStorage(storage.getBits(), numbers.length, numbers).getRaw();
	}

	/** Stays as it is while the world changes. Not for sections that change at the same time. */
	@SuppressWarnings("unchecked")
	static PackedBlocks copy(PalettedContainer<BlockState> section) {
		return section instanceof SharedContainer<?> shared
				? new PackedBlocks(((SharedContainer<BlockState>) shared).damascium$share(), false)
				: new PackedBlocks(section.data, true);
	}

	/** For looking at a section that may change meanwhile. New blocks may have numbers beyond {@link #kinds} then. */
	static PackedBlocks view(PalettedContainer<BlockState> section) {
		return new PackedBlocks(section.data, false);
	}

	/** @return how many numbers there are, or a larger number than there are blocks if they are those of the whole game */
	int kinds() {
		return states == null ? Integer.MAX_VALUE : states.length;
	}

	BlockState state(int number) {
		return states == null ? all.valueFor(number) : states[number];
	}

	/** @param index x + 16 z + 256 y */
	int number(int index) {
		int word = index * inverse >>> 20;
		return (int) (words[word] >>> (index - word * perWord) * bits) & (1 << bits) - 1;
	}

	BlockState at(int index) {
		return only != null ? only : state(number(index));
	}

	/**
	 * Reads blocks one after the other.
	 *
	 * @param to gets their numbers, each with the base added
	 * @param lanes something about each number, with the base added
	 * @return what the lanes say, shifted by one more bit for each block
	 */
	long read(int index, int count, int base, long[] lanes, char[] to, int at) {
		int word = index * inverse >>> 20;
		int skipped = index - word * perWord;
		int left = perWord - skipped;
		int mask = (1 << bits) - 1;
		long now = words[word] >>> skipped * bits;
		long found = 0;
		for (int i = 0; i < count; i++) {
			if (left == 0) {
				now = words[++word];
				left = perWord;
			}
			int number = base + ((int) now & mask);
			to[at + i] = (char) number;
			found |= lanes[number] << i;
			now >>>= bits;
			left--;
		}
		return found;
	}
}
