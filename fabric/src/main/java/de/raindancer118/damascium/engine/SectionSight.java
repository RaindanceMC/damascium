package de.raindancer118.damascium.engine;

import net.minecraft.world.level.chunk.LevelChunkSection;

/** Which sides of a section can be seen from which others, in the form {@link Grid#sight} keeps. */
final class SectionSight {
	/** Kinds of blocks that are looked at once each, instead of for each block. */
	private static final int FEW = 256;
	/** It takes a whole layer to separate two sides. */
	private static final int LAYER = 256;
	/** The outermost blocks in a word, which is four rows of 16 blocks along x. */
	private static final long WEST = 0x0001_0001_0001_0001L;
	private static final long EAST = WEST << 15;
	private static final long NORTH = 0xFFFF;
	private static final long SOUTH = NORTH << 48;
	private static final ThreadLocal<long[]> SPACE = ThreadLocal.withInitial(() -> new long[64]);

	private SectionSight() {}

	/** Reads the live section. The world may change meanwhile, but then the section gets looked at again anyway. */
	static long through(LevelChunkSection section) {
		if (section.hasOnlyAir()) {
			return Grid.OPEN;
		}
		try {
			var blocks = PackedBlocks.view(section.getStates());
			if (blocks.only != null) {
				return BlockTraits.of(blocks.only).solid ? 0 : Grid.OPEN;
			}
			long[] solid = blocks.kinds() <= FEW ? few(blocks) : many(blocks);
			return solid == null ? Grid.OPEN : through(solid);
		} catch (Throwable changed) {
			return Grid.OPEN;
		}
	}

	/** @return null if no kind of block in there is solid */
	private static long[] few(PackedBlocks blocks) {
		var lanes = new long[FEW];
		long any = 0;
		for (int number = 0; number < blocks.kinds(); number++) {
			lanes[number] = BlockTraits.of(blocks.state(number)).solid ? 1 : 0;
			any |= lanes[number];
		}
		if (any == 0) {
			return null;
		}
		long[] solid = new long[64];
		var unused = new char[64];
		for (int word = 0; word < 64; word++) {
			solid[word] = blocks.read(word << 6, 64, 0, lanes, unused, 0);
		}
		return solid;
	}

	private static long[] many(PackedBlocks blocks) {
		long[] solid = new long[64];
		for (int i = 0; i < 4096; i++) {
			if (BlockTraits.of(blocks.at(i)).solid) {
				solid[i >> 6] |= 1L << i;
			}
		}
		return solid;
	}

	/** @param solid one bit per block, x + 16 z + 256 y. Is used up. */
	static long through(long[] solid) {
		int count = 0;
		for (long word : solid) {
			count += Long.bitCount(word);
		}
		if (count < LAYER) {
			return Grid.OPEN;
		}
		if (count == 4096) {
			return 0;
		}
		long[] space = SPACE.get();
		long sight = 0;
		for (int word = 0; word < 64; word++) {
			long border = border(word);
			long open;
			while ((open = ~solid[word] & border) != 0) {
				int sides = flood(solid, space, word, Long.lowestOneBit(open));
				for (int from = 0; from < 6; from++) {
					if ((sides >> from & 1) != 0) {
						sight |= (long) sides << from * 6;
					}
				}
			}
		}
		return sight;
	}

	/** Blocks on the surface of the section. One word holds a quarter of a layer: four rows along x. */
	private static long border(int word) {
		int y = word >> 2;
		if (y == 0 || y == 15) {
			return -1;
		}
		return switch (word & 3) {
			case 0 -> WEST | EAST | NORTH;
			case 3 -> WEST | EAST | SOUTH;
			default -> WEST | EAST;
		};
	}

	/**
	 * Fills one connected space, a whole word at a time, and adds it to the solid blocks.
	 * @param space all zero, before and after.
	 * @return the sides it touches
	 */
	private static int flood(long[] solid, long[] space, int start, long first) {
		space[start] = first;
		long waiting = 1L << start;
		long touched = 0;
		while (waiting != 0) {
			int word = Long.numberOfTrailingZeros(waiting);
			waiting &= waiting - 1;
			touched |= 1L << word;
			long open = ~solid[word];
			long filled = space[word];
			long before;
			do {
				before = filled;
				filled |= ((filled & ~EAST) << 1 | (filled & ~WEST) >>> 1 | filled << 16 | filled >>> 16) & open;
			} while (filled != before);
			space[word] = filled;
			int z = word & 3;
			if (z > 0) {
				waiting |= enter(solid, space, word - 1, filled << 48);
			}
			if (z < 3) {
				waiting |= enter(solid, space, word + 1, filled >>> 48);
			}
			if (word >= 4) {
				waiting |= enter(solid, space, word - 4, filled);
			}
			if (word < 60) {
				waiting |= enter(solid, space, word + 4, filled);
			}
		}
		int sides = 0;
		while (touched != 0) {
			int word = Long.numberOfTrailingZeros(touched);
			touched &= touched - 1;
			long filled = space[word];
			space[word] = 0;
			solid[word] |= filled;
			// Down, up, north, south, west, east, like Direction
			sides |= word < 4 ? 1 : 0;
			sides |= word >= 60 ? 2 : 0;
			sides |= (word & 3) == 0 && (filled & NORTH) != 0 ? 4 : 0;
			sides |= (word & 3) == 3 && (filled & SOUTH) != 0 ? 8 : 0;
			sides |= (filled & WEST) != 0 ? 16 : 0;
			sides |= (filled & EAST) != 0 ? 32 : 0;
		}
		return sides;
	}

	/** @return the word's bit if anything new got in */
	private static long enter(long[] solid, long[] space, int word, long from) {
		long fresh = from & ~solid[word] & ~space[word];
		space[word] |= fresh;
		return fresh == 0 ? 0 : 1L << word;
	}
}
