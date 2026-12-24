package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Finds the sections that have to be on the shadow map of a pack: those that light can get into on its straight way down from the sky, and
 * that are between it and something the camera can see. Goes along that way from section to section, up through open sides, and down
 * through anything. See docs/PROOF.md, lemma 38.
 */
final class ShadowSearch {
	/**
	 * One bit per slot.
	 *
	 * @param all what has to be on the map
	 * @param whole those of them that need all of their sides, even the ones the light does not fall on
	 */
	record Found(long[] all, long[] whole) {
		boolean has(int slot) {
			return (all[slot >> 6] >>> slot & 1) != 0;
		}

		boolean isWhole(int slot) {
			return (whole[slot >> 6] >>> slot & 1) != 0;
		}

		/** Has it on the map with all of its sides until the next search. */
		void add(int slot) {
			add(slot, WHOLE);
		}

		/** Has all of these on the map with all of their sides. */
		void addAll(long[] slots) {
			for (int i = 0; i < slots.length; i++) {
				all[i] |= slots[i];
				whole[i] |= slots[i];
			}
		}

		private void add(int slot, byte answer) {
			if (answer != NO) {
				all[slot >> 6] |= 1L << slot;
			}
			if (answer == WHOLE) {
				whole[slot >> 6] |= 1L << slot;
			}
		}
	}

	/** Up to this many sections away it is worth it to ask for each one. Farther away it is enough that light only goes on, never back. */
	private static final int CLOSE = 12;
	/** Answers about a slot, 0 as long as nobody asked. */
	private static final byte NO = 1;
	private static final byte YES = 2;
	private static final byte WHOLE = 3;
	private static final int DOWN = 1;
	private static final int UP = 2;
	private static final int ALL_SIDES = 0b111111;

	private final Grid grid;
	private final int close;
	/** Whether light gets in there. */
	private final byte[] lit;
	/** Whether what is in there can be between the light and something in sight. */
	private final byte[] above;
	/** Whether light can come in there through ground that is not on the map. */
	private final byte[] cut;
	private final byte[] needed;
	/** The sections that can be seen, and all around them. */
	private final boolean[] near;
	private final SectionWalk walk;
	private final LightCone light = new LightCone();
	private float depth;
	/** Up to this many sections away from the camera something is on the map for certain. */
	private int sure;
	private int eyeX;
	private int eyeLevel;
	private int eyeZ;
	private Reach.InView inView;
	/** Nothing is in the way of the light from this level on. */
	private int open;
	/** There is only air from this level on. */
	private int clear;

	ShadowSearch(Grid grid) {
		this(grid, CLOSE);
	}

	ShadowSearch(Grid grid, int close) {
		this.grid = grid;
		this.close = close;
		lit = new byte[grid.slots()];
		above = new byte[grid.slots()];
		cut = new byte[grid.slots()];
		needed = new byte[grid.slots()];
		near = new boolean[grid.slots()];
		walk = new SectionWalk(grid.slots());
	}

	/**
	 * @param x and y and z the camera's section
	 * @param seen one bit for each slot that the camera may see something in
	 */
	Found find(int x, int y, int z, ShadowLight from, long[] seen, Reach.InView inView) {
		this.inView = inView;
		eyeX = x;
		eyeLevel = y - grid.bottom;
		eyeZ = z;
		depth = from.depth();
		sure = from.sure();
		findTop();
		widen(seen);
		var found = new Found(new long[seen.length], new long[seen.length]);
		look(from, 1, found);
		if (from.isLow()) {
			look(from, -1, found);
		}
		return found;
	}

	private void findTop() {
		open = 0;
		clear = 0;
		for (int first = 0; first < grid.slots(); first += grid.height) {
			for (int level = grid.height - 1; level >= open; level--) {
				if (grid.sight(first + level) != Grid.OPEN) {
					open = level + 1;
				}
			}
			for (int level = grid.height - 1; level >= clear; level--) {
				if (grid.state[first + level] != Grid.UNKNOWN && !isAir(first + level)) {
					clear = level + 1;
				}
			}
		}
	}

	private boolean isAir(int slot) {
		return grid.state[slot] == Grid.READY && grid.content[slot] == 0 && grid.sight[slot] == Grid.OPEN;
	}

	/** Packs smooth the edges of shadows, so they also read what is next to a place. */
	private void widen(long[] seen) {
		for (int slot = 0; slot < near.length; slot++) {
			near[slot] = (seen[slot >> 6] >>> slot & 1) != 0;
		}
		for (int first = 0; first < near.length; first += grid.height) {
			boolean below = false;
			for (int slot = first; slot < first + grid.height; slot++) {
				boolean here = near[slot];
				near[slot] = here || below || slot + 1 < first + grid.height && near[slot + 1];
				below = here;
			}
		}
		// Columns at one end of the grid may get what belongs to those at the other end. That is only more than needed
		for (int side = 2; side < 6; side += 2) {
			var before = near.clone();
			for (int column = 0; column < grid.width * grid.width; column++) {
				int first = column * grid.height;
				int one = grid.beside(column, side) * grid.height;
				int other = grid.beside(column, side + 1) * grid.height;
				for (int level = 0; level < grid.height; level++) {
					near[first + level] |= before[one + level] | before[other + level];
				}
			}
		}
	}

	private void look(ShadowLight from, int sign, Found found) {
		Arrays.fill(lit, (byte) 0);
		Arrays.fill(above, (byte) 0);
		Arrays.fill(cut, (byte) 0);
		Arrays.fill(needed, (byte) 0);
		light.set(from.towards(), sign);
		int most = from.most();
		int width = Math.min(most, grid.width / 2 + 1);
		if (width > close && open > 0) {
			flood();
		}
		// From above, because the way up ends early in what is dark already
		for (int level = Math.min(grid.height - 1, eyeLevel + most); level >= Math.max(0, eyeLevel - most); level--) {
			for (int z = eyeZ - width; z <= eyeZ + width; z++) {
				for (int x = eyeX - width; x <= eyeX + width; x++) {
					int slot = grid.slot(x, level + grid.bottom, z);
					if (slot >= 0 && (grid.content[slot] != 0 || grid.state[slot] != Grid.READY) && inView.test(x, z)) {
						found.add(slot, (grid.content[slot] & Grid.LEANS_OUT) == 0 ? need(slot) : needAround(x, level, z));
					}
				}
			}
		}
	}

	/** A face that leans out can be in any of the sections around its own. */
	private byte needAround(int x, int level, int z) {
		byte most = NO;
		for (int i = 0; i < 27 && most != WHOLE; i++) {
			int slot = grid.slot(x + i % 3 - 1, level + grid.bottom + i / 3 % 3 - 1, z + i / 9 - 1);
			most = slot < 0 || !inView.test(grid.x(slot), grid.z(slot)) ? WHOLE : (byte) Math.max(most, need(slot));
		}
		return most;
	}

	private byte need(int slot) {
		if (needed[slot] == 0) {
			boolean isCut = isCut(slot);
			needed[slot] = !isCut && !isLit(slot) || !isAbove(slot) ? NO : isCut ? WHOLE : YES;
		}
		return needed[slot];
	}

	// Is light cut off at the edge of the map?

	/**
	 * Something in the way of the light may be missing on the map, because it is too far away or because the terrain ends there. If the
	 * light comes in through the ground then, the first face it meets can be any.
	 */
	private boolean isCut(int slot) {
		if (cut[slot] == 0) {
			cut[slot] = mayBeCut(grid.x(slot), slot % grid.height, grid.z(slot)) && comesThroughGround(slot) ? YES : NO;
			walk.clear();
		}
		return cut[slot] == YES;
	}

	/** Only a look at how far the light comes from. */
	private boolean mayBeCut(int x, int level, int z) {
		if (level >= clear) {
			return false;
		}
		float way = light.wayUp(clear - level);
		if (closest(x, level, z) + way > depth) {
			return true;
		}
		int east = light.sections(0, 1, way);
		int west = light.sections(0, -1, way);
		int south = light.sections(2, 1, way);
		int north = light.sections(2, -1, way);
		return isTooFar(x - eyeX, east) || isTooFar(eyeX - x, west) || isTooFar(z - eyeZ, south) || isTooFar(eyeZ - z, north)
				|| isTooFar(level - eyeLevel, clear - 1 - level)
				|| !inView.test(x + east, z + south) || !inView.test(x + east, z - north) || !inView.test(x - west, z + south)
				|| !inView.test(x - west, z - north);
	}

	private boolean isTooFar(int away, int more) {
		return more > 0 && away + more > sure;
	}

	private float closest(int x, int level, int z) {
		return light.closest(x - eyeX, level - eyeLevel, z - eyeZ);
	}

	private boolean comesThroughGround(int start) {
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		walk.enter(start, 1);
		while (walk.hasNext()) {
			int slot = walk.next();
			int column = slot / grid.height;
			int slotX = grid.x(slot);
			int slotZ = grid.z(slot);
			for (int sides = light.sidesUp; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextX = slotX + Grid.DX[side];
				int nextZ = slotZ + Grid.DZ[side];
				int nextLevel = slot % grid.height + Grid.DY[side];
				if (nextLevel < 0 || nextLevel >= clear || !light.isOnTheWay(nextX - x, nextLevel - level, nextZ - z)) {
					continue;
				}
				if (isMissing(side, x, level, z, nextX, nextLevel, nextZ) || !isInside(column, side, slotX, slotZ)) {
					if (!isAir(slot)) {
						return true;
					}
					continue;
				}
				int next = beside(column, side, nextLevel);
				if (cut[next] != NO) {
					walk.enter(next, 1);
				}
			}
		}
		return false;
	}

	/** @return whether something in there may not be on the map although it is in the way to the given start, which is */
	private boolean isMissing(int side, int x, int level, int z, int nextX, int nextLevel, int nextZ) {
		int sign = side % 2 == 0 ? -1 : 1;
		int away = sign * (side < 2 ? nextLevel - eyeLevel : side < 4 ? nextZ - eyeZ : nextX - eyeX);
		int start = sign * (side < 2 ? level - eyeLevel : side < 4 ? z - eyeZ : x - eyeX);
		return away > sure && away > start || closest(nextX, nextLevel, nextZ) > depth;
	}

	/** @return whether the terrain goes on beyond this side, which it always does up and down */
	private boolean isInside(int column, int side, int x, int z) {
		if (side < 2) {
			return true;
		}
		int nextX = x + Grid.DX[side];
		int nextZ = z + Grid.DZ[side];
		return grid.place(grid.beside(column, side)) == Grid.column(nextX, nextZ) && inView.test(nextX, nextZ);
	}

	private int beside(int column, int side, int level) {
		return (side < 2 ? column : grid.beside(column, side)) * grid.height + level;
	}

	// Does light get in?

	private boolean isLit(int slot) {
		if (lit[slot] == 0) {
			lit[slot] = slot % grid.height >= open || getsOut(slot) ? YES : NO;
			walk.clear();
		}
		return lit[slot] == YES;
	}

	/** Follows the way up to the light. */
	private boolean getsOut(int start) {
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		// Whatever is on the sides of the section itself needs no way through it
		boolean isOut = goUp(start, light.sidesUp, x, level, z);
		while (!isOut && walk.hasNext()) {
			int slot = walk.next();
			isOut = goUp(slot, exits(slot) & light.sidesUp, x, level, z);
		}
		return isOut;
	}

	/**
	 * @param x and level and z where the way up began
	 * @return whether it is out in the light now
	 */
	private boolean goUp(int slot, int sides, int x, int level, int z) {
		int column = slot / grid.height;
		int slotX = grid.x(slot);
		int slotZ = grid.z(slot);
		for (; sides != 0; sides &= sides - 1) {
			int side = Integer.numberOfTrailingZeros(sides);
			int nextX = slotX + Grid.DX[side];
			int nextZ = slotZ + Grid.DZ[side];
			int nextLevel = slot % grid.height + Grid.DY[side];
			if (!light.isOnTheWay(nextX - x, nextLevel - level, nextZ - z)) {
				continue;
			}
			if (nextLevel < 0 || nextLevel >= open || isMissing(side, x, level, z, nextX, nextLevel, nextZ)
					|| !isInside(column, side, slotX, slotZ)) {
				return true;
			}
			int next = beside(column, side, nextLevel);
			if (lit[next] != NO) {
				walk.enter(next, 1 << (side ^ 1));
			}
		}
		return false;
	}

	/** @return the sides that can be seen from those the section was entered through */
	private int exits(int slot) {
		long sight = grid.sight(slot);
		int exits = 0;
		for (int from = walk.entered(slot); from != 0; from &= from - 1) {
			exits |= (int) (sight >>> Integer.numberOfTrailingZeros(from) * 6);
		}
		return exits;
	}

	/** Finds whatever light could get into if it only had to go on somehow. The rest is dark for certain. */
	private void flood() {
		for (int column = 0; column < grid.width * grid.width; column++) {
			long place = grid.place(column);
			if (inView.test(Grid.columnX(place), Grid.columnZ(place))) {
				shineInto(column, Grid.columnX(place), Grid.columnZ(place));
			}
		}
		while (walk.hasNext()) {
			int slot = walk.next();
			int column = slot / grid.height;
			for (int sides = exits(slot) & light.sidesDown; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextLevel = slot % grid.height + Grid.DY[side];
				if (nextLevel >= 0 && nextLevel < open && isInside(column, side, grid.x(slot), grid.z(slot))) {
					walk.enter(beside(column, side, nextLevel), 1 << (side ^ 1));
				}
			}
		}
		for (int slot = 0; slot < lit.length; slot++) {
			boolean isClose = Math.max(Math.abs(grid.x(slot) - eyeX), Math.abs(grid.z(slot) - eyeZ)) <= close;
			lit[slot] = walk.entered(slot) == 0 && slot % grid.height < open ? NO : isClose ? 0 : YES;
		}
		walk.clear();
	}

	/** Light comes into a column from above, from below if it is low, and from wherever something may be missing on the map. */
	private void shineInto(int column, int x, int z) {
		int first = column * grid.height;
		walk.enter(first + open - 1, light.sidesUp & UP);
		walk.enter(first, light.sidesUp & DOWN);
		for (int sides = light.sidesUp; sides != 0; sides &= sides - 1) {
			int side = Integer.numberOfTrailingZeros(sides);
			boolean isEdge = !isInside(column, side, x, z);
			for (int level = 0; level < open; level++) {
				if (isEdge || isMissing(side, x, level, z, x + Grid.DX[side], level + Grid.DY[side], z + Grid.DZ[side])) {
					walk.enter(first + level, 1 << side);
				}
			}
		}
	}

	// Does the shadow fall on something in sight?

	/** Shadows fall through anything here: what is behind something else only stays dark if the first one is on the map. */
	private boolean isAbove(int slot) {
		if (above[slot] == 0) {
			above[slot] = getsDown(slot) ? YES : NO;
			walk.clear();
		}
		return above[slot] == YES;
	}

	private boolean getsDown(int start) {
		if (near[start]) {
			return true;
		}
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		walk.enter(start, 1);
		while (walk.hasNext()) {
			int slot = walk.next();
			int column = slot / grid.height;
			int slotX = grid.x(slot);
			int slotZ = grid.z(slot);
			for (int sides = light.sidesDown; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextLevel = slot % grid.height + Grid.DY[side];
				if (nextLevel < 0 || nextLevel >= grid.height
						|| !light.isOnTheWay(x - slotX - Grid.DX[side], level - nextLevel, z - slotZ - Grid.DZ[side])) {
					continue;
				}
				if (!isInside(column, side, slotX, slotZ)) {
					// Distant Horizons goes on there, and so does the air
					if ((grid.sight(slot) >>> side * 6 & ~(1 << side) & ALL_SIDES) != 0) {
						return true;
					}
					continue;
				}
				int next = beside(column, side, nextLevel);
				if (near[next]) {
					return true;
				}
				if (above[next] != NO) {
					walk.enter(next, 1);
				}
			}
		}
		return false;
	}
}
