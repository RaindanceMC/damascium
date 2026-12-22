package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Finds the sections the camera can possibly see, by walking from section to section through open sides and never turning
 * back. The result holds for every place in the middle section and its neighbours and does not depend on where the camera
 * looks, so it is only needed again after crossing into another section. The exact culling happens on the GPU.
 *
 * <p>Sections come out roughly ordered by their distance in steps. docs/PROOF.md, lemma 3 says why none is missing.
 */
final class Reach {
	/** @param all every reachable slot, near first, @param slots the same as one bit per slot */
	record Result(int x, int y, int z, int[] all, long[] slots) {
		boolean contains(int slot) {
			return (slots[slot >> 6] >>> slot & 1) != 0;
		}

		/** @return true if nothing visible from this section is missing */
		boolean holdsFor(int x, int y, int z) {
			return Math.abs(x - this.x) <= 1 && Math.abs(y - this.y) <= 1 && Math.abs(z - this.z) <= 1;
		}

		/** @return those with opaque quads, near first */
		int[] opaque(byte[] content) {
			return Arrays.stream(all).filter(slot -> (content[slot] & Grid.HAS_OPAQUE) != 0).toArray();
		}

		/** @return those with translucent quads, far first */
		int[] translucent(byte[] content) {
			int[] slots = Arrays.stream(all).filter(slot -> (content[slot] & Grid.HAS_TRANSLUCENT) != 0).toArray();
			for (int i = 0; i < slots.length / 2; i++) {
				int slot = slots[i];
				slots[i] = slots[slots.length - 1 - i];
				slots[slots.length - 1 - i] = slot;
			}
			return slots;
		}
	}

	interface InView {
		boolean test(int x, int z);
	}

	/** In place of the entered side: the camera may be in here or look in from outside of the world, so every side is an exit. */
	private static final int START = 1 << 6;
	private static final int EVERYWHERE = 0b111111;
	private static final int[] DX = {0, 0, 0, 0, -1, 1};
	private static final int[] DY = {-1, 1, 0, 0, 0, 0};
	private static final int[] DZ = {0, 0, -1, 1, 0, 0};

	private final Grid grid;
	private final int[] queue;
	/** Sections that were entered through another side after they had been left. */
	private final int[] again;
	private final byte[] entered;
	/** The entrances that were known when the section was left. */
	private final byte[] followed;
	private final long[] seen;
	private int tail;
	private int againCount;

	Reach(Grid grid) {
		this.grid = grid;
		queue = new int[grid.slots()];
		again = new int[grid.slots()];
		entered = new byte[grid.slots()];
		followed = new byte[grid.slots()];
		seen = new long[(grid.slots() + 63) / 64];
	}

	/**
	 * @param cull false shows everything connected in any way, for spectators inside of blocks
	 * @param around also whatever can throw a shadow on something visible. Light may turn back, see docs/PROOF.md, lemma 6
	 */
	Result find(int cameraX, int cameraY, int cameraZ, boolean cull, boolean around, InView inView) {
		Arrays.fill(seen, 0);
		tail = 0;
		againCount = 0;
		// The neighbours count as start too. The camera may cross over before the next search is done.
		seed(cameraX, cameraY, cameraZ, inView);
		for (int z = -1; z <= 1; z++) {
			for (int y = -1; y <= 1; y++) {
				for (int x = -1; x <= 1; x++) {
					seed(cameraX + x, cameraY + y, cameraZ + z, inView);
				}
			}
		}
		// From outside of the world every section of the outermost layer can be the first
		int top = grid.bottom + grid.height - 1;
		if (cameraY <= grid.bottom) {
			seedLayer(cameraX, grid.bottom, cameraZ, inView);
		}
		// Light comes from the sky, wherever the camera is
		if (around || cameraY >= top) {
			seedLayer(cameraX, top, cameraZ, inView);
		}
		int head = 0;
		while (head < tail || againCount > 0) {
			int slot = head < tail ? queue[head++] : again[--againCount];
			int x = grid.x(slot);
			int y = grid.y(slot);
			int z = grid.z(slot);
			int exits = around ? exits(slot, cull, EVERYWHERE, EVERYWHERE)
				: exits(slot, cull, straight(x - cameraX, y - cameraY, z - cameraZ), 0) & onwards(x - cameraX, y - cameraY, z - cameraZ);
			followed[slot] = entered[slot];
			for (; exits != 0; exits &= exits - 1) {
				int direction = Integer.numberOfTrailingZeros(exits);
				int nextX = x + DX[direction];
				int nextZ = z + DZ[direction];
				int next = grid.slot(nextX, y + DY[direction], nextZ);
				if (next >= 0 && (isSeen(next) || inView.test(nextX, nextZ))) {
					visit(next, 1 << (direction ^ 1));
				}
			}
		}
		return new Result(cameraX, cameraY, cameraZ, Arrays.copyOf(queue, tail), seen.clone());
	}

	/** Directions in which a straight line can go on here. One section away from the middle the camera may still be on either side. */
	private static int onwards(int x, int y, int z) {
		return EVERYWHERE & ~((y > 1 ? 1 : 0) | (y < -1 ? 2 : 0) | (z > 1 ? 4 : 0) | (z < -1 ? 8 : 0) | (x > 1 ? 16 : 0) | (x < -1 ? 32 : 0));
	}

	/** Sides a straight line can leave through after it came in right across. Whoever is further off to the side enters and leaves at an angle. */
	private static int straight(int x, int y, int z) {
		int offX = Math.abs(x) - 2;
		int offY = Math.abs(y) - 2;
		int offZ = Math.abs(z) - 2;
		int besideX = Math.max(offY, offZ);
		int besideY = Math.max(offX, offZ);
		int besideZ = Math.max(offX, offY);
		return (-y >= besideY ? 1 : 0) | (y >= besideY ? 2 : 0) | (-z >= besideZ ? 4 : 0) | (z >= besideZ ? 8 : 0) | (-x >= besideX ? 16 : 0) | (x >= besideX ? 32 : 0);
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

	/** @param straight sides to leave through after coming in right across. @param back sides to leave through after coming in there */
	private int exits(int slot, boolean cull, int straight, int back) {
		int from = entered[slot];
		if ((from & START) != 0) {
			return EVERYWHERE;
		}
		long sight = grid.state[slot] == Grid.UNKNOWN || !cull && grid.state[slot] == Grid.READY ? Grid.OPEN : grid.sight[slot];
		int exits = 0;
		for (; from != 0; from &= from - 1) {
			int side = Integer.numberOfTrailingZeros(from);
			exits |= (int) (sight >>> side * 6) & (back | ~(1 << side)) & (straight | ~(1 << (side ^ 1)));
		}
		return exits & EVERYWHERE;
	}
}
