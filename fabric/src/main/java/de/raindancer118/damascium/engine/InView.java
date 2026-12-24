package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Draws for everything in view, worked out by the processor from the boxes of the sections alone. See docs/PROOF.md, lemma 14.
 * The arithmetic is the one of cull.csh.
 */
final class InView {
	static final int COMMAND_BYTES = 20;
	/** Sides facing the camera fall into at most this many separate runs. */
	private static final int RUNS = 4;
	private static final float MARGIN = -0.03F;
	private static final float EDGE_ON = 0.001F;
	/** Where to find its first quad, and its slot. */
	private static final int BASE = 5;
	private static final int SLOT = 6;
	private static final int NUMBERS = 7;
	private static final int LEANS_OUT = 1 << 24;

	/** Per home (see {@link SectionIds}): where the section is, its box and its first quad. */
	private int[] places = {};
	private char[] counts = {};
	/** Quads per home and layer, so empty layers cost nothing. */
	private int[] totals = {};

	private void grow(int homes) {
		places = Arrays.copyOf(places, homes * NUMBERS);
		counts = Arrays.copyOf(counts, homes * Mesh.GROUPS);
		totals = Arrays.copyOf(totals, homes * Layer.COUNT);
	}

	/**
	 * @param x in blocks, like y and z.
	 * @param low and high as in {@link Mesh}
	 */
	void describe(int home, int slot, int x, int y, int z, int low, int high, int base, int[] counts) {
		int place = home * NUMBERS;
		if (place >= places.length) {
			grow(home + home / 2 + 256);
		}
		places[place] = x;
		places[place + 1] = y;
		places[place + 2] = z;
		places[place + 3] = low | (leansOut(low, high) ? LEANS_OUT : 0);
		places[place + 4] = high;
		places[place + BASE] = base;
		places[place + SLOT] = slot;
		forget(home);
		for (int group = 0; group < Mesh.GROUPS; group++) {
			this.counts[home * Mesh.GROUPS + group] = (char) counts[group];
			totals[home * Layer.COUNT + layer(group)] += (char) counts[group];
		}
	}

	/** @return whether a box reaches out of its section, see {@link Mesh#low} */
	static boolean leansOut(int low, int high) {
		return (low & 0xFF) < 32 || (low >> 8 & 0xFF) < 32 || (low >> 16 & 0xFF) < 32 || (high & 0xFF) > 96 || (high >> 8 & 0xFF) > 96
				|| (high >> 16 & 0xFF) > 96;
	}

	void forget(int home) {
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			totals[home * Layer.COUNT + layer] = 0;
		}
	}

	private static int layer(int group) {
		return group < Mesh.TRANSLUCENT ? group / Quads.SIDES : group - Mesh.TRANSLUCENT + Layer.TRANSLUCENT;
	}

	/** The sections of one list that are in view. */
	final class Sight {
		private int[] seen = new int[256];
		/** One bit per side that faces the camera. */
		private byte[] sides = new byte[256];
		private int found;
		/** How many of them are clear, those come first. */
		private int clear;
		/** How many of the draws written last are theirs. */
		int clearDraws;

		/**
		 * Finds the sections in view, in the given order but for the clear ones, which come first.
		 *
		 * @param eye from the camera, see {@link CameraPrecision#eye}
		 * @param glance at the same view, or null
		 * @param clearTo sections count as clear if no point of them is further away from the camera
		 */
		void look(int[] homes, int count, Vector4f[] planes, Vec3 camera, Vector3f eye, ViewReach glance, float clearTo) {
			if (seen.length < count) {
				seen = new int[count + count / 2];
				sides = new byte[seen.length];
			}
			clear = 0;
			int others = seen.length;
			for (int i = 0; i < count; i++) {
				int home = homes[i];
				int place = home * NUMBERS;
				int low = places[place + 3];
				if (glance != null && !glance.meets(places[place + SLOT]) && (low & LEANS_OUT) == 0) {
					continue;
				}
				int high = places[place + 4];
				float x = (float) (places[place] - camera.x) - 8;
				float y = (float) (places[place + 1] - camera.y) - 8;
				float z = (float) (places[place + 2] - camera.z) - 8;
				float lowX = x + (low & 0xFF) / 4F;
				float lowY = y + (low >> 8 & 0xFF) / 4F;
				float lowZ = z + (low >> 16 & 0xFF) / 4F;
				float highX = x + (high & 0xFF) / 4F;
				float highY = y + (high >> 8 & 0xFF) / 4F;
				float highZ = z + (high >> 16 & 0xFF) / 4F;
				if (isInView(planes, planes.length, lowX, lowY, lowZ, highX, highY, highZ)) {
					boolean isClear = square(farther(lowX, highX)) + square(farther(lowY, highY)) + square(farther(lowZ, highZ)) < clearTo
							* clearTo;
					int at = isClear ? clear++ : --others;
					seen[at] = home;
					sides[at] = (byte) (1 << Quads.ANY | (highY > eye.y - EDGE_ON ? 1 << Quads.DOWN : 0)
							| (highX > eye.x - EDGE_ON ? 1 << Quads.WEST : 0) | (highZ > eye.z - EDGE_ON ? 1 << Quads.NORTH : 0)
							| (lowY < eye.y + EDGE_ON ? 1 << Quads.UP : 0) | (lowZ < eye.z + EDGE_ON ? 1 << Quads.SOUTH : 0)
							| (lowX < eye.x + EDGE_ON ? 1 << Quads.EAST : 0));
				}
			}
			// The others were written from the end on
			for (int first = others, last = seen.length - 1; first < last; first++, last--) {
				int home = seen[first];
				seen[first] = seen[last];
				seen[last] = home;
				byte side = sides[first];
				sides[first] = sides[last];
				sides[last] = side;
			}
			found = clear + seen.length - others;
			System.arraycopy(seen, others, seen, clear, found - clear);
			System.arraycopy(sides, others, sides, clear, found - clear);
		}

		/** @return room for how many draws {@link #write} needs */
		int most(int layer) {
			return layer < Layer.OPAQUE ? RUNS * found : found;
		}

		/**
		 * Writes the draws of one layer for the sections found last.
		 * @return how many there are
		 */
		int write(int layer, long to) {
			return write(layer, to, 0);
		}

		/** @param firsts where the first vertices go, counted from the lengths in bytes. 0 for whole commands */
		int write(int layer, long to, long firsts) {
			long at = to;
			int size = firsts == 0 ? COMMAND_BYTES : 4;
			for (int i = 0; i < found; i++) {
				if (i == clear) {
					clearDraws = (int) ((at - to) / size);
				}
				int home = seen[i];
				if (totals[home * Layer.COUNT + layer] == 0) {
					continue;
				}
				int first = places[home * NUMBERS + BASE];
				for (int before = 0; before < layer; before++) {
					first += totals[home * Layer.COUNT + before];
				}
				if (layer >= Layer.OPAQUE) {
					at = put(at, first, totals[home * Layer.COUNT + layer], home, firsts);
					continue;
				}
				int group = home * Mesh.GROUPS + layer * Quads.SIDES;
				int run = 0;
				for (int side = 0; side < Quads.SIDES; side++) {
					int quads = counts[group + side];
					if (quads == 0) {
						continue;
					}
					if ((sides[i] >> side & 1) != 0) {
						run += quads;
					} else if (run > 0) {
						at = put(at, first - run, run, home, firsts);
						run = 0;
					}
					first += quads;
				}
				if (run > 0) {
					at = put(at, first - run, run, home, firsts);
				}
			}
			int draws = (int) ((at - to) / size);
			if (clear == found) {
				clearDraws = draws;
			}
			return draws;
		}
	}

	private static float farther(float low, float high) {
		return Math.max(-low, high);
	}

	private static float square(float value) {
		return value * value;
	}

	/** @param count how many of the planes matter */
	static boolean isInView(Vector4f[] planes, int count, float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		for (int i = 0; i < count; i++) {
			var plane = planes[i];
			if (plane.x * (plane.x > 0 ? highX : lowX) + plane.y * (plane.y > 0 ? highY : lowY) + plane.z * (plane.z > 0 ? highZ : lowZ)
					+ plane.w < MARGIN) {
				return false;
			}
		}
		return true;
	}

	private static long put(long at, int first, int quads, int home, long firsts) {
		MemoryUtil.memPutInt(at, 6 * quads);
		if (firsts != 0) {
			MemoryUtil.memPutInt(at + firsts, 4 * first);
			return at + 4;
		}
		MemoryUtil.memPutInt(at + 4, 1);
		MemoryUtil.memPutInt(at + 8, 0);
		MemoryUtil.memPutInt(at + 12, 4 * first);
		MemoryUtil.memPutInt(at + 16, home);
		return at + COMMAND_BYTES;
	}
}
