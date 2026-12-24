package de.raindancer118.damascium.horizon;

/** Turns the blocks of a chunk into {@link Columns}. See docs/proof/horizon.md, 1. */
final class ChunkScan {
	static final int SIDE = 16;

	/** A chunk that does not change meanwhile. Heights count from the floor of the world. */
	interface Blocks {
		int height();

		/** @return the number of the block state */
		int state(int x, int y, int z);

		/** @return as in {@link Run#light} */
		int light(int x, int y, int z);

		int biome(int x, int y, int z);

		/** @return whether these 16 layers are nothing but air under the open sky */
		boolean isSky(int section);
	}

	/** What the numbers of the block states stand for. */
	interface Meaning {
		Substance substance(int state);

		/** @return the state that stands for all those that look the same from far away */
		int look(int state);

		/** @return the number of a {@link Substance#COVER}, from 1 on */
		int cover(int state);
	}

	private static final int SECTION = 16;
	private static final int OPEN_SKY = 0xF0;
	/** Of the blocks around one: those next to its sides darken two of its corners each, the others one. */
	private static final int SIDE_CORNERS = 2;

	private final Meaning meaning;
	/** Whether light comes from the sky in this world. */
	private final boolean hasSky;

	ChunkScan(Meaning meaning, boolean hasSky) {
		this.meaning = meaning;
		this.hasSky = hasSky;
	}

	Columns scan(Blocks blocks) {
		int height = blocks.height();
		while (height > 0 && blocks.isSky((height - 1) / SECTION)) {
			height = (height - 1) / SECTION * SECTION;
		}
		var columns = new Columns.Writer(SIDE);
		for (int z = 0; z < SIDE; z++) {
			for (int x = 0; x < SIDE; x++) {
				scan(blocks, x, z, height, columns);
			}
		}
		return columns.finish();
	}

	private void scan(Blocks blocks, int x, int z, int height, Columns.Writer to) {
		// Whether the last block was in a gap, and whether any of that gap sees the sky
		boolean isGap = true;
		boolean isLit = true;
		// Of the block above, 0 if that is solid
		int light = hasSky ? OPEN_SKY : 0;
		int cover = 0;
		boolean isBelowSolid = false;
		int surface = 0;
		for (int y = height - 1; y >= 0; y--) {
			int state = blocks.state(x, y, z);
			var substance = meaning.substance(state);
			if (substance == Substance.NOTHING || substance == Substance.COVER) {
				if (!isGap) {
					isGap = true;
					isLit = !hasSky;
				}
				light = blocks.light(x, y, z);
				isLit |= light >>> 4 > 0;
				cover = substance == Substance.COVER ? meaning.cover(state) : 0;
				isBelowSolid = false;
				continue;
			}
			if (isGap && !isLit) {
				// The run above goes on, even if that is water
				to.extendTo(y + 1);
				light = 0;
				cover = 0;
				isBelowSolid = true;
			}
			if (!to.hasAny()) {
				surface = y;
			}
			boolean isClear = substance == Substance.CLEAR;
			int shade = isBelowSolid || isClear ? 0 : shade(blocks, x, y + 1, z, height);
			to.add(Run.of(y, y + 1, meaning.look(state), shade, light, cover, isClear));
			isGap = false;
			isBelowSolid = !isClear;
			light = isClear ? blocks.light(x, y, z) : 0;
			cover = 0;
		}
		to.endColumn(blocks.biome(x, surface, z));
	}

	/** @return as in {@link Run#shade}, of a block with nothing solid at y above it. Those in the next chunks do not count */
	private int shade(Blocks blocks, int x, int y, int z, int height) {
		if (y >= height) {
			return 0;
		}
		int dark = 0;
		int all = 0;
		for (int nextZ = Math.max(0, z - 1); nextZ <= Math.min(SIDE - 1, z + 1); nextZ++) {
			for (int nextX = Math.max(0, x - 1); nextX <= Math.min(SIDE - 1, x + 1); nextX++) {
				if (nextX != x || nextZ != z) {
					int corners = nextX == x || nextZ == z ? SIDE_CORNERS : 1;
					all += corners;
					dark += meaning.substance(blocks.state(nextX, y, nextZ)) == Substance.SOLID ? corners : 0;
				}
			}
		}
		return Math.round((float) Run.MOST_SHADE * dark / all);
	}
}
