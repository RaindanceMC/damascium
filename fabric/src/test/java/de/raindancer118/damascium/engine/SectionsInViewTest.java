package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class SectionsInViewTest {
	/** Normals of the sides in the order of Quads, the one in the middle has none. */
	private static final int[][] NORMALS = {{0, -1, 0}, {-1, 0, 0}, {0, 0, -1}, null, {0, 1, 0}, {0, 0, 1}, {1, 0, 0}};
	private static final int SLOTS = 400;

	private final Random random = new Random(1);
	private final DrawTable table = new DrawTable();
	private final SectionsInView inView = new SectionsInView(table);
	private final int[][] counts = new int[SLOTS][Mesh.GROUPS];
	private final int[] bases = new int[SLOTS];
	private final int[] leaks = new int[SLOTS];
	private final int[][] places = new int[SLOTS][3];
	private final int[][] lows = new int[SLOTS][3];
	private final int[][] highs = new int[SLOTS][3];

	private static int pack(int[] corner) {
		return corner[0] | corner[1] << 8 | corner[2] << 16;
	}

	private void fill() {
		int base = 0;
		for (int slot = 0; slot < SLOTS; slot++) {
			for (int axis = 0; axis < 3; axis++) {
				places[slot][axis] = 16 * (random.nextInt(17) - 8);
				lows[slot][axis] = 32 + random.nextInt(65);
				highs[slot][axis] = lows[slot][axis] + random.nextInt(97 - lows[slot][axis]);
			}
			for (int group = 0; group < Mesh.GROUPS; group++) {
				counts[slot][group] = random.nextInt(3) == 0 ? 0 : 1 + random.nextInt(90);
			}
			leaks[slot] = random.nextInt(128);
			bases[slot] = base;
			for (int count : counts[slot]) {
				base += count;
			}
			table.describe(slot, 7 * slot, places[slot][0], places[slot][1], places[slot][2], pack(lows[slot]), pack(highs[slot]),
					bases[slot], counts[slot], leaks[slot]);
		}
	}

	private static boolean contains(Vector4f[] planes, double x, double y, double z) {
		for (var plane : planes) {
			if (plane.x * x + plane.y * y + plane.z * z + plane.w < 0) {
				return false;
			}
		}
		return true;
	}

	@Test
	void everyFaceInViewIsDrawnOnceAndInOrder() {
		fill();
		int[] order = random.ints(0, SLOTS).distinct().limit(SLOTS).toArray();
		var planes = new Vector4f[6];
		int leftOut = 0;
		int fogFree = 0;
		for (int look = 0; look < 40; look++) {
			var camera = new Vec3(random.nextDouble() * 60 - 30, random.nextDouble() * 60 - 30, random.nextDouble() * 60 - 30);
			var matrix = new Matrix4f().perspective(1.2F, 1.78F, 0.05F, 600).rotateX(random.nextFloat() * 3 - 1.5F)
					.rotateY(random.nextFloat() * 6.3F);
			for (int i = 0; i < 6; i++) {
				planes[i] = matrix.frustumPlane(i, new Vector4f());
			}
			var eye = new Vector3f(random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F);
			float fogFreeDistance = look % 4 == 0 ? 0 : look % 4 == 1 ? Float.MAX_VALUE : random.nextFloat() * 200;
			inView.find(order, SLOTS, planes, camera, eye, null, fogFreeDistance);
			for (int layer = 0; layer < Layer.COUNT; layer++) {
				int most = inView.mostDraws(layer);
				long memory = MemoryUtil.nmemAlloc(Math.max(1, (long) most * SectionsInView.COMMAND_BYTES));
				int draws = inView.write(layer, memory);
				assertTrue(draws <= most, draws + " of " + most);
				var drawn = new boolean[SLOTS][];
				int before = -1;
				int[] ranks = new int[SLOTS];
				for (int i = 0; i < SLOTS; i++) {
					ranks[order[i]] = i;
				}
				int endBefore = 0;
				for (int draw = 0; draw < draws; draw++) {
					if (draw == inView.fogFreeDraws) {
						before = -1;
					}
					long at = memory + (long) draw * SectionsInView.COMMAND_BYTES;
					int quads = MemoryUtil.memGetInt(at) / 6;
					int first = MemoryUtil.memGetInt(at + 12) / 4;
					int slot = MemoryUtil.memGetInt(at + 16);
					assertEquals(1, MemoryUtil.memGetInt(at + 4));
					assertEquals(0, MemoryUtil.memGetInt(at + 8));
					assertTrue(ranks[slot] >= before, "the order of the sections changed");
					assertTrue(ranks[slot] > before || first >= endBefore, "the order of the runs changed");
					before = ranks[slot];
					assertEquals(draw < inView.fogFreeDraws, farthest(slot, camera) < fogFreeDistance);
					fogFree += draw < inView.fogFreeDraws ? 1 : 0;
					endBefore = first + quads;
					int total = 0;
					for (int count : counts[slot]) {
						total += count;
					}
					drawn[slot] = drawn[slot] == null ? new boolean[total] : drawn[slot];
					for (int quad = first - bases[slot]; quad < first - bases[slot] + quads; quad++) {
						assertTrue(!drawn[slot][quad], "drawn twice");
						drawn[slot][quad] = true;
					}
				}
				MemoryUtil.nmemFree(memory);
				leftOut += check(layer, planes, camera, eye, drawn);
			}
		}
		assertTrue(leftOut > 100_000, "it leaves out next to nothing: " + leftOut);
		assertTrue(fogFree > 1000, "next to nothing is in front of the fog: " + fogFree);
	}

	/** Lemma 39 of docs/PROOF.md. */
	private double farthest(int slot, Vec3 camera) {
		double farthest = 0;
		for (int corner = 0; corner < 8; corner++) {
			double[] at = new double[3];
			for (int axis = 0; axis < 3; axis++) {
				at[axis] = places[slot][axis] + ((corner >> axis & 1) == 0 ? lows : highs)[slot][axis] / 4.0 - 8;
			}
			farthest = Math.max(farthest, camera.distanceTo(new Vec3(at[0], at[1], at[2])));
		}
		return farthest;
	}

	/** @return how many quads were left out, all of them for a reason */
	private int check(int layer, Vector4f[] planes, Vec3 camera, Vector3f eye, boolean[][] drawn) {
		int leftOut = 0;
		for (int slot = 0; slot < SLOTS; slot++) {
			int quad = 0;
			for (int group = 0; group < Mesh.GROUPS; group++) {
				int groupsLayer = group < Mesh.TRANSLUCENT ? group / Quads.SIDES : group - Mesh.TRANSLUCENT + Layer.TRANSLUCENT;
				var normal = group < Mesh.TRANSLUCENT ? NORMALS[group % Quads.SIDES] : null;
				for (int i = 0; i < counts[slot][group]; i++, quad++) {
					boolean isDrawn = drawn[slot] != null && drawn[slot][quad];
					if (groupsLayer != layer) {
						assertTrue(!isDrawn, "belongs to another layer");
						continue;
					}
					if (isDrawn) {
						continue;
					}
					leftOut++;
					// Any point of the box may be part of such a face
					double x = place(slot, 0) - camera.x;
					double y = place(slot, 1) - camera.y;
					double z = place(slot, 2) - camera.z;
					boolean faces = normal == null || normal[0] * (x - eye.x) + normal[1] * (y - eye.y) + normal[2] * (z - eye.z) < 0;
					assertTrue(!faces || !contains(planes, x, y, z), "a visible face is missing");
				}
			}
		}
		return leftOut;
	}

	private double place(int slot, int axis) {
		double low = lows[slot][axis] / 4.0 - 8;
		double high = highs[slot][axis] / 4.0 - 8;
		return places[slot][axis] + low + random.nextDouble() * (high - low);
	}

	/**
	 * Lemma 7 of docs/PROOF.md: only full blocks lose the sides that look away from the light, and only where the first of them is there.
	 */
	@Test
	void aLightSeesTheBacksOfWhatHasHoles() {
		fill();
		var light = new SectionsInView(table, true);
		int[] entries = IntStream.range(0, SLOTS).map(slot -> slot % 3 == 0 ? slot | 1 << 31 : slot).toArray();
		// High up in the south-west
		var eye = new Vector3f(-4E5F, 8E5F, 4E5F);
		int falls = 1 << Quads.ANY | 1 << Quads.UP | 1 << Quads.WEST | 1 << Quads.SOUTH;
		light.find(entries, SLOTS, new Vector4f[0], Vec3.ZERO, eye, null, 0);
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			long memory = MemoryUtil.nmemAlloc((long) light.mostDraws(layer) * SectionsInView.COMMAND_BYTES);
			int draws = light.write(layer, memory);
			int[] drawn = new int[SLOTS];
			for (int draw = 0; draw < draws; draw++) {
				long at = memory + (long) draw * SectionsInView.COMMAND_BYTES;
				drawn[MemoryUtil.memGetInt(at + 16)] += MemoryUtil.memGetInt(at) / 6;
			}
			MemoryUtil.nmemFree(memory);
			for (int slot = 0; slot < SLOTS; slot++) {
				int sides = layer != Layer.SOLID || slot % 3 == 0 ? 127 : falls | leaks[slot];
				int wanted = 0;
				for (int side = 0; side < Quads.SIDES; side++) {
					wanted += (sides >> side & 1) * counts[slot][layer * Quads.SIDES + side];
				}
				assertEquals(wanted, drawn[slot]);
			}
		}
	}

	/** Lemma 29 of docs/PROOF.md. */
	@Test
	void oldCardsGetTheSameDraws() {
		fill();
		var planes = new Vector4f[6];
		var matrix = new Matrix4f().perspective(1.2F, 1.78F, 0.05F, 600).rotateY(1);
		for (int i = 0; i < 6; i++) {
			planes[i] = matrix.frustumPlane(i, new Vector4f());
		}
		inView.find(random.ints(0, SLOTS).distinct().limit(SLOTS).toArray(), SLOTS, planes, new Vec3(5, 3, -9), new Vector3f(), null, 0);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			int most = inView.mostDraws(layer);
			long commands = MemoryUtil.nmemAlloc((long) most * SectionsInView.COMMAND_BYTES);
			long pairs = MemoryUtil.nmemAlloc(8L * most);
			int draws = inView.write(layer, commands);
			assertTrue(draws > 10);
			assertEquals(draws, inView.write(layer, pairs, 4L * most));
			for (int i = 0; i < draws; i++) {
				long command = commands + (long) i * SectionsInView.COMMAND_BYTES;
				assertEquals(MemoryUtil.memGetInt(command), MemoryUtil.memGetInt(pairs + 4L * i));
				assertEquals(MemoryUtil.memGetInt(command + 12), MemoryUtil.memGetInt(pairs + 4L * most + 4L * i));
			}
			MemoryUtil.nmemFree(commands);
			MemoryUtil.nmemFree(pairs);
		}
	}

	@Test
	void whatIsGoneIsNotDrawn() {
		fill();
		var planes = new Vector4f[6];
		var matrix = new Matrix4f().perspective(1.2F, 1.78F, 0.05F, 600);
		for (int i = 0; i < 6; i++) {
			planes[i] = matrix.frustumPlane(i, new Vector4f());
		}
		for (int slot = 0; slot < SLOTS; slot++) {
			table.forget(slot);
		}
		inView.find(random.ints(0, SLOTS).distinct().limit(SLOTS).toArray(), SLOTS, planes, Vec3.ZERO, new Vector3f(), null, 0);
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			assertEquals(0, inView.write(layer, MemoryUtil.NULL));
		}
	}
}
