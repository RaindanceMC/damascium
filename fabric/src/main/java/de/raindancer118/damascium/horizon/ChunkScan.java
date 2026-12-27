package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Turns the blocks of a chunk into {@link Columns}. See docs/proof/horizon.md, 1. Most of a chunk is air or buried, so it goes down each
 * column in strides, for which every 16 blocks of it have a bit in one number. One of these can be used again and again, but only by one
 * thread at a time.
 */
final class ChunkScan {
	static final int SIDE = 16;
	private static final int LAYER = SIDE * SIDE;
	/** The number of its state. */
	static final int AIR = 0;

	/** A chunk that does not change meanwhile. Heights count from the floor of the world. */
	interface Blocks {
		int height();

		/** @return the number of the block state */
		int state(int x, int y, int z);

		/** All {@link #state}s of 16 layers at once, with air above the {@link #height}. */
		default void read(int section, Layers to) {
			for (int i = 0; i < Layers.BLOCKS; i++) {
				int y = section * SIDE + i / LAYER;
				to.blocks[i] = y < height() ? state(i % SIDE, y, i / SIDE % SIDE) : AIR;
			}
			to.sortOut();
		}

		/** @return light of blocks in the lower four bits, that of the sky in the others */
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

		/** @return the look of what stands in a block without filling it, or 0 for nothing */
		int plant(int state);
	}

	private static final int OPEN_SKY = 0xF0;
	/** Of the blocks around one: those next to its sides darken two of its corners each, the others one. */
	private static final int SIDE_CORNERS = 2;
	private static final long BURIED = Run.of(0, 1, Run.BURIED, 0, 0, 0, false);
	private static final char ALL = Character.MAX_VALUE;

	/** What the {@link Meaning} says about a state. */
	private record Kind(int state, Substance substance, int look, int plant) {
		boolean isSolid() {
			return substance == Substance.SOLID;
		}

		/** Whether there is nothing to see. */
		boolean isEmpty() {
			return substance == Substance.NOTHING && plant == 0;
		}
	}

	final Meaning meaning;
	/** Whether light comes from the sky in this world. */
	private final boolean hasSky;
	private final int sea;
	private final Int2ObjectOpenHashMap<Kind> known = new Int2ObjectOpenHashMap<>();
	private Blocks blocks;
	/** Above that is only air. */
	private int height;
	private int sections;
	/** Of each section its blocks, and what they are. */
	private Layers[] layers = {};
	private Kind[][] kinds = {};
	/** Which blocks are {@link Kind#isSolid}: a number for each column of each section, the lowest bit is the lowest block. */
	private char[] solid = {};
	/** Which ones are {@link Kind#isEmpty}. */
	private char[] empty = {};
	/** Which ones are only solid because {@link #fillCaves} has filled them up. */
	private char[] filled = {};
	private Columns.Writer plants;

	/** @param sea as in {@link Caves} */
	ChunkScan(Meaning meaning, boolean hasSky, int sea) {
		this.meaning = meaning;
		this.hasSky = hasSky;
		this.sea = sea;
	}

	Columns scan(Blocks blocks) {
		this.blocks = blocks;
		height = blocks.height();
		while (height > 0 && blocks.isSky((height - 1) / SIDE)) {
			height = (height - 1) / SIDE * SIDE;
		}
		sections = (height + SIDE - 1) / SIDE;
		if (solid.length < sections * LAYER) {
			solid = new char[sections * LAYER];
			empty = new char[sections * LAYER];
			filled = new char[sections * LAYER];
			kinds = new Kind[sections][];
			layers = Stream.generate(Layers::new).limit(sections).toArray(Layers[]::new);
		}
		for (int section = 0; section < sections; section++) {
			read(section);
		}
		Arrays.fill(filled, 0, sections * LAYER, (char) 0);
		for (int column = 0; column < LAYER; column++) {
			fillCaves(column);
		}
		var columns = new Columns.Writer(SIDE);
		plants = new Columns.Writer(SIDE, true);
		for (int column = 0; column < LAYER; column++) {
			scan(column, columns);
		}
		this.blocks = null;
		return columns.finish(plants.finish());
	}

	private void read(int section) {
		var from = layers[section];
		blocks.read(section, from);
		var found = new Kind[from.count];
		// Two bits for each, so that both numbers grow at once
		var bits = new int[found.length];
		int any = 0;
		int all = -1;
		for (int i = 0; i < found.length; i++) {
			found[i] = kind(from.states[i]);
			bits[i] = (found[i].isSolid() ? 1 : 0) | (found[i].isEmpty() ? 1 << SIDE : 0);
			any |= bits[i];
			all &= bits[i];
		}
		kinds[section] = found;
		int first = section * LAYER;
		if (any == all) {
			Arrays.fill(solid, first, first + LAYER, found[0].isSolid() ? ALL : 0);
			Arrays.fill(empty, first, first + LAYER, found[0].isEmpty() ? ALL : 0);
			return;
		}
		var both = new int[LAYER];
		var states = from.blocks;
		for (int layer = 0; layer < SIDE; layer++) {
			for (int column = 0; column < LAYER; column++) {
				both[column] |= bits[states[layer * LAYER + column]] << layer;
			}
		}
		for (int column = 0; column < LAYER; column++) {
			solid[first + column] = (char) both[column];
			empty[first + column] = (char) (both[column] >>> SIDE);
		}
	}

	private Kind kind(int column, int y) {
		int section = y / SIDE;
		var all = kinds[section];
		return all[all.length == 1 ? 0 : layers[section].blocks[y % SIDE * LAYER + column]];
	}

	private Kind kind(int state) {
		var kind = known.get(state);
		if (kind == null) {
			kind = new Kind(state, meaning.substance(state), meaning.look(state), meaning.plant(state));
			known.put(state, kind);
		}
		return kind;
	}

	private boolean isSolid(int x, int y, int z) {
		return (solid[(y / SIDE * SIDE + z) * SIDE + x] >> y % SIDE & 1) != 0;
	}

	/** @return a bit for each of 16 blocks where all six around a solid one are solid. Below the world nobody can look at it */
	private int buried(int section, int x, int z) {
		int at = (section * SIDE + z) * SIDE + x;
		int own = solid[at];
		if (own == 0 || x == 0 || x == SIDE - 1 || z == 0 || z == SIDE - 1) {
			return 0;
		}
		int above = section + 1 < sections ? solid[at + LAYER] & 1 : 0;
		int below = section > 0 ? solid[at - LAYER] >> SIDE - 1 : 1;
		return own & (own >> 1 | above << SIDE - 1) & (own << 1 | below) & solid[at - 1] & solid[at + 1] & solid[at - SIDE]
				& solid[at + SIDE];
	}

	/**
	 * As {@link Caves} does later on anyway. Here it saves all the different blocks in the walls, and the water in a cave is known to be
	 * dark as well.
	 */
	private void fillCaves(int column) {
		int roof = 0;
		for (int y = Math.min(height, sea + Caves.LEAST_ROOF) - 1; y > 0;) {
			int rock = alike(solid, column, y, 0);
			roof += rock;
			y -= rock;
			int bottom = y + 1 - alike(solid, column, y, ALL);
			if (bottom <= 0) {
				return;
			}
			if (roof >= Caves.LEAST_ROOF && y < sea && isDark(column, bottom, y)) {
				roof += y + 1 - bottom;
				fill(column, bottom, y);
			} else {
				roof = 0;
			}
			y = bottom - 1;
		}
	}

	/** @return how many blocks from this one downwards have a bit in these numbers, or none if the numbers are turned around */
	private static int alike(char[] bits, int column, int y, int turn) {
		int low = y;
		while (low >= 0) {
			int all = stride(bits[low / SIDE * LAYER + column] ^ turn, low % SIDE);
			low -= all;
			if (all == 0 || low % SIDE != SIDE - 1) {
				break;
			}
		}
		return y - low;
	}

	private boolean isDark(int column, int bottom, int top) {
		for (int y = bottom; y <= top; y++) {
			if (blocks.light(column % SIDE, y, column / SIDE) >= Run.FAINT) {
				return false;
			}
		}
		return true;
	}

	private void fill(int column, int bottom, int top) {
		for (int y = bottom; y <= top; y++) {
			int at = y / SIDE * LAYER + column;
			filled[at] |= (char) (1 << y % SIDE);
			solid[at] |= filled[at];
			empty[at] &= (char) ~filled[at];
		}
	}

	/** What a cave is filled up with. */
	private Kind rockAbove(int column, int y) {
		int rock = y + 1;
		while ((filled[rock / SIDE * LAYER + column] >> rock % SIDE & 1) != 0) {
			rock++;
		}
		return kind(column, rock);
	}

	/** @return how many bits from this one downwards are set */
	private static int stride(int bits, int from) {
		return Integer.numberOfLeadingZeros(~(bits << Integer.SIZE - 1 - from));
	}

	private void scan(int column, Columns.Writer to) {
		int x = column % SIDE;
		int z = column / SIDE;
		// Whether the last block was in a gap, and whether any of that gap sees the sky
		boolean isGap = true;
		boolean isLit = hasSky;
		// Of the block above, 0 if that is solid
		int light = hasSky ? OPEN_SKY : 0;
		int cover = 0;
		boolean isBelowSolid = false;
		int surface = 0;
		int buried = 0;
		for (int y = height - 1; y >= 0;) {
			int layer = y % SIDE;
			if (layer == SIDE - 1 || y == height - 1) {
				buried = buried(y / SIDE, x, z);
			}
			int hidden = stride(buried, layer);
			if (hidden > 0) {
				to.add(Run.at(BURIED, y));
				y -= hidden;
				to.extendTo(y + 1);
				continue;
			}
			int inCave = stride(filled[y / SIDE * LAYER + column] & ~buried, layer);
			if (inCave > 0) {
				to.add(Run.of(y + 1 - inCave, y + 1, rockAbove(column, y).look, 0, 0, 0, false));
				y -= inCave;
				continue;
			}
			int nothing = stride(empty[y / SIDE * LAYER + column], layer);
			var kind = nothing > 0 ? null : kind(column, y);
			if (nothing > 0 || kind.substance == Substance.NOTHING || kind.substance == Substance.COVER) {
				isLit &= isGap;
				isGap = true;
				if (nothing == 0) {
					scanPlant(x, y, z, kind);
				}
				int lowest = y - Math.max(nothing, 1) + 1;
				while (!isLit && y > lowest) {
					isLit = blocks.light(x, y--, z) >= Run.FAINT;
				}
				light = blocks.light(x, lowest, z);
				isLit |= light >= Run.FAINT;
				cover = nothing == 0 && kind.substance == Substance.COVER ? meaning.cover(kind.state) : 0;
				isBelowSolid = false;
				y = lowest - 1;
				continue;
			}
			scanPlant(x, y, z, kind);
			if (!to.hasAny()) {
				surface = y;
			}
			if (isGap && isLit && light < Run.FAINT) {
				light |= Run.FAINT;
			}
			boolean isClear = kind.substance == Substance.CLEAR;
			int shade = isBelowSolid || isClear ? 0 : shade(x, y + 1, z);
			to.add(Run.of(y, y + 1, kind.look, shade, light, cover, isClear));
			isGap = false;
			isBelowSolid = !isClear;
			light = isClear ? blocks.light(x, y, z) : 0;
			cover = 0;
			y--;
		}
		to.endColumn(blocks.biome(x, surface, z));
		plants.endColumn(Columns.UNKNOWN);
	}

	/** Those in dark caves are left out, nobody sees them from far away. */
	private void scanPlant(int x, int y, int z, Kind kind) {
		if (kind.plant != 0) {
			int light = blocks.light(x, y, z);
			if (light >= Run.FAINT || kind.substance == Substance.CLEAR || !hasSky) {
				plants.add(Run.of(y, y + 1, kind.plant, 0, Run.lightOfPlant(light), 0, false));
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
