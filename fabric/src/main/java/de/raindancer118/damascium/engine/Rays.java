package de.raindancer118.damascium.engine;

import java.util.Arrays;
import org.joml.Vector3f;

/**
 * Finds the sections that have to be on the map of a shader pack's light: those that light can get into on its straight way down from the
 * sky, and that are between it and something the camera can see. Goes along that way from section to section, up through open sides, and
 * down through anything. See docs/PROOF.md, lemma 38.
 */
final class Rays {
	/**
	 * Where the light comes from, and how far its map reaches
	 *
	 * @param towards of length 1
	 * @param reach how many blocks away from the camera along each axis a section on the map may begin
	 * @param depth how many blocks something on the map may be closer to the light than the camera
	 */
	record Light(Vector3f towards, float reach, float depth) {
		/** The cosines of three degrees and of a bit less */
		private static final float SAME = 0.99863F;
		private static final float ALMOST_SAME = 0.9991F;
		/** This close to the horizon the other one of sun and moon may take over, which is just across. */
		private static final float LOW = 0.12F;
		/** A section counts as this much larger on each side, as with Iris and Sodium. The same is in cull.csh. */
		private static final float MARGIN = 1.125F;

		/** @return how many sections there may be along each axis between the camera's and one that begins this many blocks away */
		static int sections(float reach) {
			return (int) Math.ceil((reach + MARGIN) / 16);
		}

		/** The camera may already be next door. */
		private int most() {
			return sections(reach) + 1;
		}

		/** Up to here sections are on the map for certain, from wherever in its own section the camera looks. */
		private int sure() {
			return sections(reach) - 1;
		}

		private boolean isLow() {
			return Math.abs(towards.y) < LOW;
		}

		/** @return whether whatever was found for this one is still right */
		boolean holdsFor(Light now) {
			return isAlike(now) && isWithin(now, SAME);
		}

		/** @return whether it is time to look again, long before it does not hold any more */
		boolean isOld(Light now) {
			return !isAlike(now) || !isWithin(now, ALMOST_SAME);
		}

		private boolean isAlike(Light now) {
			return now != null && reach == now.reach && depth == now.depth;
		}

		private boolean isWithin(Light now, float cosine) {
			float along = towards.dot(now.towards);
			return along > cosine || isLow() && along < -cosine;
		}
	}

	/**
	 * One bit per slot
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

		/** Has it on the map with all of its sides until the next search */
		void add(int slot) {
			add(slot, WHOLE);
		}

		private void add(int slot, byte kind) {
			if (kind != NO) {
				all[slot >> 6] |= 1L << slot;
			}
			if (kind == WHOLE) {
				whole[slot >> 6] |= 1L << slot;
			}
		}
	}

	/** Longer than the difference between two directions that are three degrees apart */
	private static final float SPREAD = 0.055F;
	/** Up to this many sections away it is worth it to ask for each one. Farther away it is enough that light only goes on, never back. */
	private static final int CLOSE = 12;
	/** Farther than any world reaches, in sections */
	private static final int ENDLESS = 1 << 20;
	/** What is known about a slot. 0 is nothing. */
	private static final byte NO = 1;
	private static final byte YES = 2;
	private static final byte WHOLE = 3;
	/** By side, as in Direction */
	private static final int[] AXIS = {1, 1, 2, 2, 0, 0};

	private final Grid grid;
	private final int close;
	/** Whether light gets in there */
	private final byte[] lit;
	/** Whether what is in there can be between the light and something in sight */
	private final byte[] above;
	/** Whether light can come in there through ground that is not on the map */
	private final byte[] cut;
	private final byte[] needed;
	/** The sections that can be seen, and all around them */
	private final boolean[] near;
	/** Sides that a way came in through, one bit for each */
	private final byte[] entered;
	/** The entrances that were known when the section was left. */
	private final byte[] followed;
	private int[] queue = new int[256];
	private int[] again = new int[256];
	private int tail;
	private int againCount;
	private final float[] light = new float[3];
	/** The sides that the way to the light can leave a section through, and those of the way back */
	private int towards;
	private int back;
	private float depth;
	private int sure;
	private int eyeX;
	private int eyeLevel;
	private int eyeZ;
	private Reach.InView inView;
	/** Nothing is in the way of the light from this level on. */
	private int open;
	/** There is only air from this level on. */
	private int clear;

	Rays(Grid grid) {
		this(grid, CLOSE);
	}

	Rays(Grid grid, int close) {
		this.grid = grid;
		this.close = close;
		lit = new byte[grid.slots()];
		above = new byte[grid.slots()];
		cut = new byte[grid.slots()];
		needed = new byte[grid.slots()];
		near = new boolean[grid.slots()];
		entered = new byte[grid.slots()];
		followed = new byte[grid.slots()];
	}

	/**
	 * @param x and y and z the camera's section.
	 * @param seen one bit for each slot that the camera may see something in
	 */
	Found find(int x, int y, int z, Light light, long[] seen, Reach.InView inView) {
		this.inView = inView;
		eyeX = x;
		eyeLevel = y - grid.bottom;
		eyeZ = z;
		depth = light.depth;
		sure = light.sure();
		findTop();
		widen(seen);
		var found = new Found(new long[seen.length], new long[seen.length]);
		look(light, 1, found);
		if (light.isLow()) {
			look(light, -1, found);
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

	private void look(Light from, int sign, Found found) {
		Arrays.fill(lit, (byte) 0);
		Arrays.fill(above, (byte) 0);
		Arrays.fill(cut, (byte) 0);
		Arrays.fill(needed, (byte) 0);
		towards = 0;
		back = 0;
		for (int side = 0; side < 6; side++) {
			light[AXIS[side]] = sign * from.towards.get(AXIS[side]);
			if ((side % 2 == 0 ? -light[AXIS[side]] : light[AXIS[side]]) > -SPREAD) {
				towards |= 1 << side;
				back |= 1 << (side ^ 1);
			}
		}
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

	/**
	 * Something in the way of the light may be missing on the map, because it is too far away or because the terrain ends there. If the
	 * light
	 * comes in through the ground then, the first face it meets can be any.
	 */
	private boolean isCut(int slot) {
		if (cut[slot] == 0) {
			cut[slot] = mayBeCut(grid.x(slot), slot % grid.height, grid.z(slot)) && comesThroughGround(slot) ? YES : NO;
			forgetWay();
		}
		return cut[slot] == YES;
	}

	/** Only a look at how far the light comes from. */
	private boolean mayBeCut(int x, int level, int z) {
		if (level >= clear) {
			return false;
		}
		float slow = light[1] - SPREAD;
		float way = slow <= 0 ? Float.POSITIVE_INFINITY : 16 * (clear - level) / slow;
		if (closest(x, level, z) + way > depth) {
			return true;
		}
		int east = sections(light[0], way);
		int west = sections(-light[0], way);
		int south = sections(light[2], way);
		int north = sections(-light[2], way);
		return isTooFar(x - eyeX, east) || isTooFar(eyeX - x, west) || isTooFar(z - eyeZ, south) || isTooFar(eyeZ - z, north)
				|| isTooFar(level - eyeLevel, clear - 1 - level)
				|| !inView.test(x + east, z + south) || !inView.test(x + east, z - north) || !inView.test(x - west, z + south)
				|| !inView.test(x - west, z - north);
	}

	private boolean comesThroughGround(int start) {
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		enter(start, 1);
		for (int head = 0; head < tail;) {
			int slot = queue[head++];
			int column = slot / grid.height;
			int height = slot % grid.height;
			int columnX = grid.x(slot);
			int columnZ = grid.z(slot);
			for (int sides = towards; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextX = columnX + Reach.DX[side];
				int nextZ = columnZ + Reach.DZ[side];
				int nextLevel = height + (side == 0 ? -1 : side == 1 ? 1 : 0);
				if (nextLevel < 0 || nextLevel >= clear || !isOnTheWay(nextX - x, nextLevel - level, nextZ - z)) {
					continue;
				}
				if (isMissing(side, x, level, z, nextX, nextLevel, nextZ) || side >= 2 && !isInView(column, side, columnX, columnZ)) {
					if (!isAir(slot)) {
						return true;
					}
					continue;
				}
				int next = (side < 2 ? column : grid.beside(column, side)) * grid.height + nextLevel;
				if (cut[next] != NO) {
					enter(next, 1);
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

	private boolean isTooFar(int away, int more) {
		return more > 0 && away + more > sure;
	}

	/** @return how many sections further along an axis the light can come from on a way of this length */
	private static int sections(float speed, float way) {
		return speed + SPREAD <= 0 ? 0 : (int) Math.min(ENDLESS, Math.ceil((speed + SPREAD) * way / 16));
	}

	/** @return how much closer to the light than the camera something in there can be. The camera may be next door */
	private float closest(int x, int level, int z) {
		return most(0, x - eyeX) + most(1, level - eyeLevel) + most(2, z - eyeZ);
	}

	private float most(int axis, int away) {
		float low = 16 * away - 32;
		float high = 16 * away + 32;
		float slow = light[axis] - SPREAD;
		float fast = light[axis] + SPREAD;
		return Math.max(Math.max(slow * low, slow * high), Math.max(fast * low, fast * high));
	}

	/** Whatever light could get into if it only had to go on somehow. The rest is dark for certain. */
	private void flood() {
		for (int column = 0; column < grid.width * grid.width; column++) {
			long place = grid.place(column);
			int x = Grid.columnX(place);
			int z = Grid.columnZ(place);
			if (!inView.test(x, z)) {
				continue;
			}
			int first = column * grid.height;
			enter(first + open - 1, towards & 2);
			enter(first, towards & 1);
			for (int side = 0; side < 6; side++) {
				boolean isEdge = side >= 2 && !isInView(column, side, x, z);
				for (int level = 0; level < open && (towards >> side & 1) != 0; level++) {
					if (isEdge || isMissing(side, x, level, z, x + Reach.DX[side], level + (side == 0 ? -1 : side == 1 ? 1 : 0),
							z + Reach.DZ[side])) {
						enter(first + level, 1 << side);
					}
				}
			}
		}
		for (int head = 0; head < tail || againCount > 0;) {
			int slot = head < tail ? queue[head++] : again[--againCount];
			followed[slot] = entered[slot];
			int column = slot / grid.height;
			int level = slot % grid.height;
			for (int sides = exits(grid.sight(slot), entered[slot]) & back; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextLevel = level + (side == 0 ? -1 : side == 1 ? 1 : 0);
				boolean isInside = side < 2 ? nextLevel >= 0 && nextLevel < open : isInView(column, side, grid.x(slot), grid.z(slot));
				if (isInside) {
					enter((side < 2 ? column : grid.beside(column, side)) * grid.height + nextLevel, 1 << (side ^ 1));
				}
			}
		}
		for (int slot = 0; slot < lit.length; slot++) {
			boolean isClose = Math.max(Math.abs(grid.x(slot) - eyeX), Math.abs(grid.z(slot) - eyeZ)) <= close;
			lit[slot] = entered[slot] == 0 && slot % grid.height < open ? NO : isClose ? 0 : YES;
		}
		forgetWay();
	}

	private boolean isInView(int column, int side, int x, int z) {
		int nextX = x + Reach.DX[side];
		int nextZ = z + Reach.DZ[side];
		return grid.place(grid.beside(column, side)) == Grid.column(nextX, nextZ) && inView.test(nextX, nextZ);
	}

	private void enter(int slot, int sides) {
		if ((entered[slot] | sides) == entered[slot]) {
			return;
		}
		if (entered[slot] == 0) {
			followed[slot] = 0;
			queue = withRoom(queue, tail);
			queue[tail++] = slot;
		} else if (entered[slot] == followed[slot]) {
			again = withRoom(again, againCount);
			again[againCount++] = slot;
		}
		entered[slot] |= (byte) sides;
	}

	private void forgetWay() {
		for (int i = 0; i < tail; i++) {
			entered[queue[i]] = 0;
		}
		tail = 0;
		againCount = 0;
	}

	private static int[] withRoom(int[] list, int count) {
		return count < list.length ? list : Arrays.copyOf(list, 2 * count);
	}

	private static int exits(long sight, int from) {
		int exits = 0;
		for (; from != 0; from &= from - 1) {
			exits |= (int) (sight >>> Integer.numberOfTrailingZeros(from) * 6);
		}
		return exits;
	}

	private boolean isLit(int slot) {
		if (lit[slot] == 0) {
			lit[slot] = slot % grid.height >= open || goUp(slot) ? YES : NO;
			forgetWay();
		}
		return lit[slot] == YES;
	}

	private boolean goUp(int start) {
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		// Whatever is on the sides of the section itself needs no way through it
		boolean isOut = leave(start, towards, x, level, z);
		for (int head = 0; !isOut && (head < tail || againCount > 0);) {
			int slot = head < tail ? queue[head++] : again[--againCount];
			followed[slot] = entered[slot];
			isOut = leave(slot, exits(grid.sight(slot), entered[slot]) & towards, x, level, z);
		}
		return isOut;
	}

	/**
	 * @param x and level and z where the way up began.
	 * @return whether it is out in the light now
	 */
	private boolean leave(int slot, int sides, int x, int level, int z) {
		int column = slot / grid.height;
		int height = slot % grid.height;
		int columnX = grid.x(slot);
		int columnZ = grid.z(slot);
		for (; sides != 0; sides &= sides - 1) {
			int side = Integer.numberOfTrailingZeros(sides);
			int nextX = columnX + Reach.DX[side];
			int nextZ = columnZ + Reach.DZ[side];
			int nextLevel = height + (side == 0 ? -1 : side == 1 ? 1 : 0);
			if (!isOnTheWay(nextX - x, nextLevel - level, nextZ - z)) {
				continue;
			}
			if (nextLevel < 0 || nextLevel >= open || isMissing(side, x, level, z, nextX, nextLevel, nextZ)
					|| side >= 2 && !isInView(column, side, columnX, columnZ)) {
				return true;
			}
			int next = (side < 2 ? column : grid.beside(column, side)) * grid.height + nextLevel;
			if (lit[next] != NO) {
				enter(next, 1 << (side ^ 1));
			}
		}
		return false;
	}

	/** Shadows fall through anything here: what is behind something else only stays dark if the first one is on the map. */
	private boolean isAbove(int slot) {
		if (above[slot] == 0) {
			above[slot] = goDown(slot) ? YES : NO;
			forgetWay();
		}
		return above[slot] == YES;
	}

	private boolean goDown(int start) {
		if (near[start]) {
			return true;
		}
		int x = grid.x(start);
		int z = grid.z(start);
		int level = start % grid.height;
		enter(start, 1);
		for (int head = 0; head < tail;) {
			int slot = queue[head++];
			int column = slot / grid.height;
			int height = slot % grid.height;
			int columnX = grid.x(slot);
			int columnZ = grid.z(slot);
			for (int sides = back; sides != 0; sides &= sides - 1) {
				int side = Integer.numberOfTrailingZeros(sides);
				int nextLevel = height + (side == 0 ? -1 : side == 1 ? 1 : 0);
				if (nextLevel < 0 || nextLevel >= grid.height
						|| !isOnTheWay(x - columnX - Reach.DX[side], level - nextLevel, z - columnZ - Reach.DZ[side])) {
					continue;
				}
				if (side >= 2 && !isInView(column, side, columnX, columnZ)) {
					// Distant Horizons goes on there, and so does the air
					if ((grid.sight(slot) >>> side * 6 & ~(1 << side) & 0b111111) != 0) {
						return true;
					}
					continue;
				}
				int next = (side < 2 ? column : grid.beside(column, side)) * grid.height + nextLevel;
				if (near[next]) {
					return true;
				}
				if (above[next] != NO) {
					enter(next, 1);
				}
			}
		}
		return false;
	}

	/** @return whether light through the section this many further can fall into the one where the way began */
	private boolean isOnTheWay(int x, int y, int z) {
		float least = 0;
		float most = Float.MAX_VALUE;
		for (int axis = 0; axis < 3; axis++) {
			int away = 16 * (axis == 0 ? x : axis == 1 ? y : z);
			float fast = light[axis] + SPREAD;
			float slow = light[axis] - SPREAD;
			// After a way of t the place is between slow * t and fast * t, and has to touch the box somewhere from away - 16 to away + 16
			if (fast > 0) {
				least = Math.max(least, (away - 16) / fast);
			} else if (away > 16) {
				return false;
			} else if (fast < 0) {
				most = Math.min(most, (away - 16) / fast);
			}
			if (slow < 0) {
				least = Math.max(least, (away + 16) / slow);
			} else if (away < -16) {
				return false;
			} else if (slow > 0) {
				most = Math.min(most, (away + 16) / slow);
			}
		}
		return least <= most + 0.01F;
	}
}
