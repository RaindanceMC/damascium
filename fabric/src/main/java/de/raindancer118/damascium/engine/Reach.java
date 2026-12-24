package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Finds the sections the camera can possibly see, by walking from section to section through open sides and never turning back. The result
 * holds for every place in the middle section and its neighbours and does not depend on where the camera looks, so it is only needed again
 * after crossing into another section. The exact culling happens on the GPU.
 *
 * <p>Sections come out ordered by their distance in steps, so whatever is behind another comes later. docs/PROOF.md, lemma 3 says why none
 * is missing, lemma 21 why that order is enough to blend them.
 */
final class Reach {
	/** Which columns of sections anybody wants to see at all. */
	interface InView {
		boolean test(int x, int z);
	}

	/** In place of the entered side: the camera may be in here or look in from outside of the world, so every side is an exit. */
	static final byte START = 1 << 6;
	private static final int EVERYWHERE = 0b111111;

	private final Grid grid;
	/** Every section that was found, in the order in which that happened. */
	private final int[] queue;
	private int tail;
	/** How many steps each of the queue is away from the camera's section, if nothing was in the way. */
	private final int[] steps;
	/** Sections that were entered through another side after they had been left. */
	private final int[] again;
	private int againCount;
	private final long[] seen;
	/** The sides each section was entered through. */
	private final byte[] entered;
	/** Those that were known when the section was left. */
	private final byte[] followed;
	private ShadowSearch shadows;

	/** The section the camera is in, and which columns count in the search that is running. */
	private int cameraX;
	private int cameraY;
	private int cameraZ;
	private InView inView;

	Reach(Grid grid) {
		this.grid = grid;
		queue = new int[grid.slots()];
		steps = new int[grid.slots()];
		again = new int[grid.slots()];
		seen = new long[(grid.slots() + 63) / 64];
		entered = new byte[grid.slots()];
		followed = new byte[grid.slots()];
	}

	/**
	 * @param cull false shows everything connected in any way, for spectators inside of blocks
	 * @param around everything that has any connection to the sky as well, for shader packs that follow light around corners
	 * @param light also whatever can throw a shadow in it. Null without shadows
	 */
	Reachable find(int cameraX, int cameraY, int cameraZ, boolean cull, boolean around, ShadowLight light, InView inView) {
		this.cameraX = cameraX;
		this.cameraY = cameraY;
		this.cameraZ = cameraZ;
		this.inView = inView;
		boolean isLit = light != null && !around && cull;
		long[] close = isLit && light.close() > 0 ? closeTo(light) : null;
		// The neighbours count as start too. The camera may cross over before the next search is done.
		walk(cull, around, 1);
		long[] visible = seen.clone();
		var lit = isLit ? addLit(light, close) : null;
		int[] all = nearFirst();
		long[] slots = seen.clone();
		if (around || !cull) {
			return new Reachable(cameraX, cameraY, cameraZ, all, slots, visible, slots, null, null, null);
		}
		walk(true, false, 0);
		int[] way = grid.slot(cameraX, cameraY, cameraZ) < 0 ? null : nearFirst();
		return new Reachable(cameraX, cameraY, cameraZ, all, slots, visible, seen.clone(), way, light, lit);
	}

	/** @return one bit for each slot that has to be on the map of the light because it is so close */
	private long[] closeTo(ShadowLight light) {
		walk(true, true, 1);
		int most = ShadowLight.sections(light.close()) + 1;
		var close = new long[seen.length];
		for (int i = 0; i < tail; i++) {
			int slot = queue[i];
			if (Math.abs(grid.x(slot) - cameraX) <= most && Math.abs(grid.y(slot) - cameraY) <= most
					&& Math.abs(grid.z(slot) - cameraZ) <= most) {
				close[slot >> 6] |= 1L << slot;
			}
		}
		return close;
	}

	/** @param close what is on the map in any case, or null */
	private ShadowSearch.Found addLit(ShadowLight light, long[] close) {
		if (shadows == null) {
			shadows = new ShadowSearch(grid);
		}
		var lit = shadows.find(cameraX, cameraY, cameraZ, light, seen, inView);
		if (close != null) {
			lit.addAll(close);
		}
		for (int i = 0; i < seen.length; i++) {
			for (long left = lit.all()[i] & ~seen[i]; left != 0; left &= left - 1) {
				add(i * 64 + Long.numberOfTrailingZeros(left));
			}
		}
		return lit;
	}

	/** Adds a section that no line of sight led to. */
	private void add(int slot) {
		steps[tail] = Math.abs(grid.x(slot) - cameraX) + Math.abs(grid.y(slot) - cameraY) + Math.abs(grid.z(slot) - cameraZ);
		visit(slot, START);
	}

	/** @return the queue sorted by {@link #steps}, those with as many in the order they were found */
	private int[] nearFirst() {
		if (tail == 0) {
			return new int[0];
		}
		int least = Integer.MAX_VALUE;
		int most = 0;
		for (int i = 0; i < tail; i++) {
			least = Math.min(least, steps[i]);
			most = Math.max(most, steps[i]);
		}
		int[] next = new int[most - least + 2];
		for (int i = 0; i < tail; i++) {
			next[steps[i] - least + 1]++;
		}
		for (int i = 1; i < next.length; i++) {
			next[i] += next[i - 1];
		}
		int[] sorted = new int[tail];
		for (int i = 0; i < tail; i++) {
			sorted[next[steps[i] - least]++] = queue[i];
		}
		return sorted;
	}

	/** @param room how many sections the camera may be away from the given one */
	private void walk(boolean cull, boolean around, int room) {
		Arrays.fill(seen, 0);
		tail = 0;
		againCount = 0;
		seedStart(around, room);
		int head = 0;
		while (head < tail || againCount > 0) {
			boolean isFirst = head < tail;
			int slot = isFirst ? queue[head] : again[--againCount];
			int column = slot / grid.height;
			int level = slot - column * grid.height;
			long place = grid.place(column);
			int awayX = Grid.columnX(place) - cameraX;
			int awayY = grid.bottom + level - cameraY;
			int awayZ = Grid.columnZ(place) - cameraZ;
			if (isFirst) {
				steps[head++] = Math.abs(awayX) + Math.abs(awayY) + Math.abs(awayZ);
			}
			int exits = around ? exits(slot, cull, EVERYWHERE, EVERYWHERE)
					: exits(slot, cull, straight(awayX, awayY, awayZ, room), 0) & onwards(awayX, awayY, awayZ, room);
			followed[slot] = entered[slot];
			leave(column, level, exits);
		}
		addLeaning();
	}

	/** Goes on to the neighbours behind these sides. */
	private void leave(int column, int level, int exits) {
		long place = grid.place(column);
		for (; exits != 0; exits &= exits - 1) {
			int direction = Integer.numberOfTrailingZeros(exits);
			int entrance = 1 << (direction ^ 1);
			if (direction < 2) {
				int nextLevel = level + Grid.DY[direction];
				if (nextLevel >= 0 && nextLevel < grid.height) {
					visit(column * grid.height + nextLevel, entrance);
				}
				continue;
			}
			int beside = grid.beside(column, direction);
			int x = Grid.columnX(place) + Grid.DX[direction];
			int z = Grid.columnZ(place) + Grid.DZ[direction];
			int next = beside * grid.height + level;
			if (grid.place(beside) == Grid.column(x, z) && (isSeen(next) || inView.test(x, z))) {
				visit(next, entrance);
			}
		}
	}

	private void seedStart(boolean around, int room) {
		seed(cameraX, cameraY, cameraZ);
		for (int z = -room; z <= room; z++) {
			for (int y = -room; y <= room; y++) {
				for (int x = -room; x <= room; x++) {
					seed(cameraX + x, cameraY + y, cameraZ + z);
				}
			}
		}
		// From outside of the world every section of the outermost layer can be the first
		int top = grid.bottom + grid.height - 1;
		if (cameraY - room < grid.bottom) {
			seedLayer(grid.bottom);
		}
		// Light comes from the sky, wherever the camera is
		if (around || cameraY + room > top) {
			seedLayer(top);
		}
	}

	private void seedLayer(int y) {
		for (int ring = 0; ring <= 2 * grid.distance + 2; ring++) {
			for (int x = -ring; x <= ring; x++) {
				int z = ring - Math.abs(x);
				seed(cameraX + x, y, cameraZ + z);
				seed(cameraX + x, y, cameraZ - z);
			}
		}
	}

	private void seed(int x, int y, int z) {
		int slot = grid.slot(x, y, z);
		if (slot >= 0 && !isSeen(slot) && inView.test(x, z)) {
			visit(slot, START);
		}
	}

	/** A line of sight can meet a face that leans out of its section without passing that one. */
	private void addLeaning() {
		for (int slot = 0; slot < grid.slots(); slot++) {
			if ((grid.content[slot] & Grid.LEANS_OUT) == 0 || isSeen(slot)) {
				continue;
			}
			int x = grid.x(slot);
			int y = grid.y(slot);
			int z = grid.z(slot);
			if (inView.test(x, z) && isAnySeenAround(x, y, z)) {
				add(slot);
			}
		}
	}

	/** What lies beyond the search counts as seen. */
	private boolean isAnySeenAround(int x, int y, int z) {
		for (int i = 0; i < 27; i++) {
			int besideX = x + i % 3 - 1;
			int besideZ = z + i / 9 - 1;
			int beside = grid.slot(besideX, y + i / 3 % 3 - 1, besideZ);
			if (beside < 0 || isSeen(beside) || !inView.test(besideX, besideZ)) {
				return true;
			}
		}
		return false;
	}

	/** Directions in which a straight line can go on here. Where the camera may be, it may still be on either side. */
	private static int onwards(int x, int y, int z, int room) {
		return EVERYWHERE & ~((y > room ? 1 : 0) | (y < -room ? 2 : 0) | (z > room ? 4 : 0) | (z < -room ? 8 : 0) | (x > room ? 16 : 0)
				| (x < -room ? 32 : 0));
	}

	/**
	 * Sides a straight line can leave through after it came in right across. Whoever is further off to the side enters and leaves at an
	 * angle.
	 */
	private static int straight(int x, int y, int z, int room) {
		int offX = Math.abs(x) - 2 * room;
		int offY = Math.abs(y) - 2 * room;
		int offZ = Math.abs(z) - 2 * room;
		int besideX = Math.max(offY, offZ);
		int besideY = Math.max(offX, offZ);
		int besideZ = Math.max(offX, offY);
		return (-y >= besideY ? 1 : 0) | (y >= besideY ? 2 : 0) | (-z >= besideZ ? 4 : 0) | (z >= besideZ ? 8 : 0)
				| (-x >= besideX ? 16 : 0) | (x >= besideX ? 32 : 0);
	}

	private boolean isSeen(int slot) {
		return (seen[slot >> 6] >>> slot & 1) != 0;
	}

	private void visit(int slot, int side) {
		if (!isSeen(slot)) {
			seen[slot >> 6] |= 1L << slot;
			entered[slot] = (byte) side;
			followed[slot] = 0;
			queue[tail++] = slot;
		} else if ((entered[slot] & (side | START)) == 0) {
			if (entered[slot] == followed[slot]) {
				again[againCount++] = slot;
			}
			entered[slot] |= (byte) side;
		}
	}

	/**
	 * @param straight sides to leave through after coming in right across.
	 * @param back sides to leave through after coming in there
	 */
	private int exits(int slot, boolean cull, int straight, int back) {
		return pass(!cull && grid.state[slot] == Grid.READY ? Grid.OPEN : grid.sight(slot), entered[slot], straight, back);
	}

	/**
	 * @param from the sides to come in through.
	 * @return the sides to leave through
	 */
	static int pass(long sight, int from, int straight, int back) {
		if ((from & START) != 0) {
			return EVERYWHERE;
		}
		int exits = 0;
		for (; from != 0; from &= from - 1) {
			int side = Integer.numberOfTrailingZeros(from);
			exits |= (int) (sight >>> side * 6) & (back | ~(1 << side)) & (straight | ~(1 << (side ^ 1)));
		}
		return exits & EVERYWHERE;
	}
}
