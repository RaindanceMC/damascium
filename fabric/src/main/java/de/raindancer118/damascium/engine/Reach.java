package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the sections the camera can possibly see, by walking from section to section through open sides and never turning back. The result
 * holds for every place in the middle section and its neighbours and does not depend on where the camera looks, so it is only needed again
 * after crossing into another section. The exact culling happens on the GPU.
 *
 * <p>Sections come out ordered by their distance in steps, so whatever is behind another comes later. docs/PROOF.md, lemma 3 says why none
 * is missing, lemma 21 why that order is enough to blend them.
 */
final class Reach {
	/**
	 * @param all every reachable slot, near first
	 * @param slots the same as one bit per slot
	 * @param visible those that are not only there for their shadows
	 * @param near those that are enough as long as the eye stays in the middle section
	 * @param way the same, near first, or null if lines of sight do not matter or begin outside of the world
	 * @param light what throws shadows, null without any or if everything does
	 * @param lit what has to be on the map of this light
	 */
	record Result(int x, int y, int z, int[] all, long[] slots, long[] visible, long[] near, int[] way, ShadowLight light,
			ShadowSearch.Found lit) {
		boolean contains(int slot) {
			return (slots[slot >> 6] >>> slot & 1) != 0;
		}

		boolean isVisible(int slot) {
			return (visible[slot >> 6] >>> slot & 1) != 0;
		}

		boolean isNear(int slot) {
			return (near[slot >> 6] >>> slot & 1) != 0;
		}

		/** @return whether the section can throw a shadow, false if nobody asked */
		boolean throwsShadow(int slot) {
			return lit != null && lit.has(slot);
		}

		/** @return true if nothing visible from here is missing, wherever walking moves the eye */
		boolean holdsFor(Vec3 camera) {
			return isWithin(camera.x, x) && isWithin(camera.y, y) && isWithin(camera.z, z);
		}

		private static boolean isWithin(double camera, int section) {
			return camera >= 16 * (section - 1) + EYE && camera < 16 * (section + 2) - EYE;
		}

		/** @return true if {@link #near} holds for an eye at this place */
		boolean isIn(double eyeX, double eyeY, double eyeZ) {
			return Math.floor(eyeX / 16) == x && Math.floor(eyeY / 16) == y && Math.floor(eyeZ / 16) == z;
		}

		/** @return those with opaque quads, first the ones {@link #isNear near} holds, each part near first */
		int[] opaque(byte[] content) {
			int[] found = new int[all.length];
			int count = 0;
			for (int slot : all) {
				if ((content[slot] & Grid.HAS_OPAQUE) != 0 && isNear(slot)) {
					found[count++] = slot;
				}
			}
			for (int slot : all) {
				if ((content[slot] & Grid.HAS_OPAQUE) != 0 && !isNear(slot)) {
					found[count++] = slot;
				}
			}
			return Arrays.copyOf(found, count);
		}

		int countNear(int[] slots) {
			int count = 0;
			for (int slot : slots) {
				count += isNear(slot) ? 1 : 0;
			}
			return count;
		}

		int[] near(int[] slots) {
			int[] found = new int[slots.length];
			int count = 0;
			for (int slot : slots) {
				if (isNear(slot)) {
					found[count++] = slot;
				}
			}
			return Arrays.copyOf(found, count);
		}

		/** @return those with translucent quads, far first */
		int[] translucent(byte[] content) {
			int[] found = new int[all.length];
			int first = found.length;
			for (int slot : all) {
				if ((content[slot] & Grid.HAS_TRANSLUCENT) != 0) {
					found[--first] = slot;
				}
			}
			return Arrays.copyOfRange(found, first, found.length);
		}
	}

	interface InView {
		boolean test(int x, int z);
	}

	/** How far the eye may be from where the camera is, in blocks. Minecraft needs a tenth. */
	private static final double EYE = 0.5;
	/** In place of the entered side: the camera may be in here or look in from outside of the world, so every side is an exit. */
	static final byte START = 1 << 6;
	private static final int EVERYWHERE = 0b111111;
	/** Steps to the next section by side, as in Direction. */
	static final int[] DX = {0, 0, 0, 0, -1, 1};
	static final int[] DY = {-1, 1, 0, 0, 0, 0};
	static final int[] DZ = {0, 0, -1, 1, 0, 0};

	private final Grid grid;
	private final int[] queue;
	/** How many steps each of the queue is away from the camera's section, if nothing was in the way. */
	private final int[] steps;
	/** Sections that were entered through another side after they had been left. */
	private final int[] again;
	private final byte[] entered;
	/** The entrances that were known when the section was left. */
	private final byte[] followed;
	private final long[] seen;
	private int tail;
	private int againCount;
	private ShadowSearch rays;

	Reach(Grid grid) {
		this.grid = grid;
		queue = new int[grid.slots()];
		steps = new int[grid.slots()];
		again = new int[grid.slots()];
		entered = new byte[grid.slots()];
		followed = new byte[grid.slots()];
		seen = new long[(grid.slots() + 63) / 64];
	}

	/**
	 * @param cull false shows everything connected in any way, for spectators inside of blocks
	 * @param around everything that has any connection to the sky as well, for shader packs that follow light around corners
	 * @param light also whatever can throw a shadow in it. Null without shadows
	 */
	Result find(int cameraX, int cameraY, int cameraZ, boolean cull, boolean around, ShadowLight light, InView inView) {
		// The neighbours count as start too. The camera may cross over before the next search is done.
		walk(cameraX, cameraY, cameraZ, cull, around, 1, inView);
		long[] visible = seen.clone();
		var lit = light == null || around || !cull ? null : addLit(cameraX, cameraY, cameraZ, light, inView);
		int[] all = nearFirst();
		long[] slots = seen.clone();
		if (around || !cull) {
			return new Result(cameraX, cameraY, cameraZ, all, slots, visible, slots, null, null, null);
		}
		walk(cameraX, cameraY, cameraZ, true, false, 0, inView);
		return new Result(cameraX, cameraY, cameraZ, all, slots, visible, seen.clone(),
				grid.slot(cameraX, cameraY, cameraZ) < 0 ? null : nearFirst(), light, lit);
	}

	private ShadowSearch.Found addLit(int cameraX, int cameraY, int cameraZ, ShadowLight light, InView inView) {
		if (rays == null) {
			rays = new ShadowSearch(grid);
		}
		var lit = rays.find(cameraX, cameraY, cameraZ, light, seen, inView);
		for (int i = 0; i < seen.length; i++) {
			for (long left = lit.all()[i] & ~seen[i]; left != 0; left &= left - 1) {
				add(i * 64 + Long.numberOfTrailingZeros(left), cameraX, cameraY, cameraZ);
			}
		}
		return lit;
	}

	private void add(int slot, int cameraX, int cameraY, int cameraZ) {
		steps[tail] = Math.abs(grid.x(slot) - cameraX) + Math.abs(grid.y(slot) - cameraY) + Math.abs(grid.z(slot) - cameraZ);
		visit(slot, START);
	}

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
	private void walk(int cameraX, int cameraY, int cameraZ, boolean cull, boolean around, int room, InView inView) {
		Arrays.fill(seen, 0);
		tail = 0;
		againCount = 0;
		seed(cameraX, cameraY, cameraZ, inView);
		for (int z = -room; z <= room; z++) {
			for (int y = -room; y <= room; y++) {
				for (int x = -room; x <= room; x++) {
					seed(cameraX + x, cameraY + y, cameraZ + z, inView);
				}
			}
		}
		// From outside of the world every section of the outermost layer can be the first
		int top = grid.bottom + grid.height - 1;
		if (cameraY - room < grid.bottom) {
			seedLayer(cameraX, grid.bottom, cameraZ, inView);
		}
		// Light comes from the sky, wherever the camera is
		if (around || cameraY + room > top) {
			seedLayer(cameraX, top, cameraZ, inView);
		}
		int head = 0;
		while (head < tail || againCount > 0) {
			boolean first = head < tail;
			int slot = first ? queue[head] : again[--againCount];
			int column = slot / grid.height;
			int level = slot - column * grid.height;
			long place = grid.place(column);
			int x = Grid.columnX(place);
			int z = Grid.columnZ(place);
			int awayX = x - cameraX;
			int awayY = grid.bottom + level - cameraY;
			int awayZ = z - cameraZ;
			if (first) {
				steps[head++] = Math.abs(awayX) + Math.abs(awayY) + Math.abs(awayZ);
			}
			int exits = around ? exits(slot, cull, EVERYWHERE, EVERYWHERE)
					: exits(slot, cull, straight(awayX, awayY, awayZ, room), 0) & onwards(awayX, awayY, awayZ, room);
			followed[slot] = entered[slot];
			for (; exits != 0; exits &= exits - 1) {
				int direction = Integer.numberOfTrailingZeros(exits);
				int entrance = 1 << (direction ^ 1);
				if (direction == 0) {
					if (level > 0) {
						visit(slot - 1, entrance);
					}
				} else if (direction == 1) {
					if (level < grid.height - 1) {
						visit(slot + 1, entrance);
					}
				} else {
					int beside = grid.beside(column, direction);
					int nextX = x + DX[direction];
					int nextZ = z + DZ[direction];
					int next = beside * grid.height + level;
					if (grid.place(beside) == Grid.column(nextX, nextZ) && (isSeen(next) || inView.test(nextX, nextZ))) {
						visit(next, entrance);
					}
				}
			}
		}
		addLeaning(cameraX, cameraY, cameraZ, inView);
	}

	/** A line of sight can meet a face that leans out of its section without passing that one. */
	private void addLeaning(int cameraX, int cameraY, int cameraZ, InView inView) {
		for (int slot = 0; slot < grid.slots(); slot++) {
			if ((grid.content[slot] & Grid.LEANS_OUT) == 0 || isSeen(slot)) {
				continue;
			}
			int x = grid.x(slot);
			int y = grid.y(slot);
			int z = grid.z(slot);
			if (inView.test(x, z) && isAnySeenAround(x, y, z, inView)) {
				add(slot, cameraX, cameraY, cameraZ);
			}
		}
	}

	/** What lies beyond the search counts as seen. */
	private boolean isAnySeenAround(int x, int y, int z, InView inView) {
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

	private void seedLayer(int cameraX, int y, int cameraZ, InView inView) {
		for (int ring = 0; ring <= 2 * grid.distance + 2; ring++) {
			for (int x = -ring; x <= ring; x++) {
				int z = ring - Math.abs(x);
				seed(cameraX + x, y, cameraZ + z, inView);
				seed(cameraX + x, y, cameraZ - z, inView);
			}
		}
	}

	private void seed(int x, int y, int z, InView inView) {
		int slot = grid.slot(x, y, z);
		if (slot >= 0 && !isSeen(slot) && inView.test(x, z)) {
			visit(slot, START);
		}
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
