package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.horizon.ChunkScan.Blocks;
import de.raindancer118.damascium.horizon.ChunkScan.Meaning;

/** What {@link ChunkScan} has to come to: the rules of docs/proof/horizon.md, 1, one block after the other. */
final class PlainScan {
	private static final int SIDE = ChunkScan.SIDE;
	private static final int SECTION = 16;
	private static final int OPEN_SKY = 0xF0;
	/** Of the blocks around one: those next to its sides darken two of its corners each, the others one. */
	private static final int SIDE_CORNERS = 2;
	private static final long BURIED = Run.of(0, 1, Run.BURIED, 0, 0, 0, false);

	private final Meaning meaning;
	/** Whether light comes from the sky in this world. */
	private final boolean hasSky;
	private final int sea;
	private Blocks blocks;
	/** Above that is only air. */
	private int height;
	/** Which blocks are solid: a bit for each x, first along z, then up. */
	private char[] solid;
	/** By place, the height of the block whose look a filled up one has, 0 for all others. */
	private int[] rocks;
	private Columns.Writer plants;

	PlainScan(Meaning meaning, boolean hasSky, int sea) {
		this.meaning = meaning;
		this.hasSky = hasSky;
		this.sea = sea;
	}

	Columns scan(Blocks blocks) {
		this.blocks = blocks;
		height = blocks.height();
		while (height > 0 && blocks.isSky((height - 1) / SECTION)) {
			height = (height - 1) / SECTION * SECTION;
		}
		findSolid();
		rocks = new int[height * SIDE * SIDE];
		for (int column = 0; column < SIDE * SIDE; column++) {
			fillCaves(column % SIDE, column / SIDE);
		}
		var columns = new Columns.Writer(SIDE);
		plants = new Columns.Writer(SIDE, true);
		for (int z = 0; z < SIDE; z++) {
			for (int x = 0; x < SIDE; x++) {
				scan(x, z, columns);
			}
		}
		return columns.finish(plants.finish());
	}

	private void findSolid() {
		solid = new char[height * SIDE];
		for (int y = 0; y < height; y++) {
			for (int z = 0; z < SIDE; z++) {
				int row = 0;
				for (int x = 0; x < SIDE; x++) {
					row |= meaning.substance(blocks.state(x, y, z)) == Substance.SOLID ? 1 << x : 0;
				}
				solid[y * SIDE + z] = (char) row;
			}
		}
	}

	private void fillCaves(int x, int z) {
		int roof = 0;
		for (int y = height - 1; y >= 0; y--) {
			if (isSolid(x, y, z)) {
				roof++;
				continue;
			}
			int floor = y;
			boolean isDark = true;
			while (floor >= 0 && !isSolid(x, floor, z)) {
				isDark &= blocks.light(x, floor--, z) < Run.FAINT;
			}
			if (floor >= 0 && isDark && y < sea && roof >= Caves.LEAST_ROOF) {
				for (int filled = y; filled > floor; filled--) {
					solid[filled * SIDE + z] |= 1 << x;
					rocks[(filled * SIDE + z) * SIDE + x] = y + 1;
				}
				roof += y - floor;
			} else {
				roof = 0;
			}
			y = floor + 1;
		}
	}

	private boolean isSolid(int x, int y, int z) {
		return (solid[y * SIDE + z] >> x & 1) != 0;
	}

	/** @return a bit for each x where all six blocks around a solid one are solid. Below the world nobody can look at it */
	private int buried(int y, int z) {
		if (z == 0 || z == SIDE - 1 || y == height - 1) {
			return 0;
		}
		int row = y * SIDE + z;
		int below = y == 0 ? -1 : solid[row - SIDE];
		return solid[row] & solid[row] << 1 & solid[row] >> 1 & solid[row - 1] & solid[row + 1] & solid[row + SIDE] & below;
	}

	private void scan(int x, int z, Columns.Writer to) {
		// Whether the last block was in a gap, and whether any of that gap sees the sky
		boolean isGap = true;
		boolean isLit = hasSky;
		// Of the block above, 0 if that is solid
		int light = hasSky ? OPEN_SKY : 0;
		int cover = 0;
		boolean isBelowSolid = false;
		int surface = 0;
		for (int y = height - 1; y >= 0; y--) {
			if ((buried(y, z) >> x & 1) != 0) {
				to.add(Run.at(BURIED, y));
				continue;
			}
			int rock = rocks[(y * SIDE + z) * SIDE + x];
			if (rock > 0) {
				to.add(Run.of(y, y + 1, meaning.look(blocks.state(x, rock, z)), 0, 0, 0, false));
				continue;
			}
			int state = blocks.state(x, y, z);
			var substance = meaning.substance(state);
			scanPlant(x, y, z, state, substance);
			if (substance == Substance.NOTHING || substance == Substance.COVER) {
				isLit &= isGap;
				isGap = true;
				light = blocks.light(x, y, z);
				isLit |= light >= Run.FAINT;
				cover = substance == Substance.COVER ? meaning.cover(state) : 0;
				isBelowSolid = false;
				continue;
			}
			if (!to.hasAny()) {
				surface = y;
			}
			if (isGap && isLit && light < Run.FAINT) {
				light |= Run.FAINT;
			}
			boolean isClear = substance == Substance.CLEAR;
			int shade = isBelowSolid || isClear ? 0 : shade(x, y + 1, z);
			to.add(Run.of(y, y + 1, meaning.look(state), shade, light, cover, isClear));
			isGap = false;
			isBelowSolid = !isClear;
			light = isClear ? blocks.light(x, y, z) : 0;
			cover = 0;
		}
		to.endColumn(blocks.biome(x, surface, z));
		plants.endColumn(Columns.UNKNOWN);
	}

	/** Those in dark caves are left out, nobody sees them from far away. */
	private void scanPlant(int x, int y, int z, int state, Substance substance) {
		int plant = meaning.plant(state);
		if (plant != 0) {
			int light = blocks.light(x, y, z);
			if (light >= Run.FAINT || substance == Substance.CLEAR || !hasSky) {
				plants.add(Run.of(y, y + 1, plant, 0, Run.lightOfPlant(light), 0, false));
			}
		}
	}

	/** @return as in {@link Run#shade}, of a block with nothing solid at y above it. Those in the next chunks do not count */
	private int shade(int x, int y, int z) {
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
					dark += isSolid(nextX, y, nextZ) ? corners : 0;
				}
			}
		}
		return Math.round((float) Run.MOST_SHADE * dark / all);
	}
}
