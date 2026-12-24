package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;

/**
 * The sections {@link Reach} found around a middle one. Sets of slots have one bit per slot.
 *
 * @param all every reachable slot, near first
 * @param slots the same as a set
 * @param visible those that are not only there for their shadows
 * @param near those that are enough as long as the eye stays in the middle section
 * @param way the same, near first, or null if lines of sight do not matter or begin outside of the world
 * @param light what throws shadows, null without any or if everything does
 * @param lit what has to be on the map of this light
 */
record Reachable(int x, int y, int z, int[] all, long[] slots, long[] visible, long[] near, int[] way, ShadowLight light,
		ShadowSearch.Found lit) {
	/** How far the eye may be from where the camera is, in blocks. Minecraft needs a tenth. */
	private static final double EYE = 0.5;

	boolean contains(int slot) {
		return isIn(slots, slot);
	}

	boolean isVisible(int slot) {
		return isIn(visible, slot);
	}

	boolean isNear(int slot) {
		return isIn(near, slot);
	}

	private static boolean isIn(long[] set, int slot) {
		return (set[slot >> 6] >>> slot & 1) != 0;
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
		int nearOnes = 0;
		int count = 0;
		for (int slot : all) {
			if ((content[slot] & Grid.HAS_OPAQUE) != 0) {
				count++;
				nearOnes += isNear(slot) ? 1 : 0;
			}
		}
		int[] found = new int[count];
		int nextNear = 0;
		int nextFar = nearOnes;
		for (int slot : all) {
			if ((content[slot] & Grid.HAS_OPAQUE) != 0) {
				found[isNear(slot) ? nextNear++ : nextFar++] = slot;
			}
		}
		return found;
	}

	/** @return those with translucent quads, far first */
	int[] translucent(byte[] content) {
		int count = 0;
		for (int slot : all) {
			count += (content[slot] & Grid.HAS_TRANSLUCENT) != 0 ? 1 : 0;
		}
		int[] found = new int[count];
		for (int slot : all) {
			if ((content[slot] & Grid.HAS_TRANSLUCENT) != 0) {
				found[--count] = slot;
			}
		}
		return found;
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
}
