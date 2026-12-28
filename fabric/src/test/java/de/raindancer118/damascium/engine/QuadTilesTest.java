package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class QuadTilesTest {
	private static final int SECTIONS = 3000;
	private static final SectionsInView.Movement STILL = movement(0, 0);

	private final Random random = new Random(3);
	private final DrawTable table = new DrawTable();
	private final QuadTiles tiles = new QuadTiles(table);
	private final SectionsInView inView = new SectionsInView(table);
	private final Vector4f[] planes = new Vector4f[6];
	private final int[] all = new int[Layer.OPAQUE];
	private final int[][] counts = new int[SECTIONS][Mesh.GROUPS];

	private static SectionsInView.Movement movement(float reach, float tilt) {
		return new SectionsInView.Movement() {
			@Override
			public float reach(int layer) {
				return reach;
			}

			@Override
			public float tilt(int layer) {
				return tilt;
			}
		};
	}

	private void add(int id) {
		int[] low = new int[3];
		int[] high = new int[3];
		for (int axis = 0; axis < 3; axis++) {
			low[axis] = random.nextInt(97);
			high[axis] = low[axis] + random.nextInt(129 - low[axis]);
		}
		for (int group = 0; group < Mesh.GROUPS; group++) {
			counts[id][group] = random.nextInt(3) == 0 ? 0 : 1 + random.nextInt(90);
			if (group < Mesh.TRANSLUCENT) {
				all[group / Quads.SIDES] += counts[id][group];
			}
		}
		table.describe(id, id, 16 * (random.nextInt(65) - 32), 16 * (random.nextInt(24) - 4), 16 * (random.nextInt(65) - 32),
				low[0] | low[1] << 8 | low[2] << 16, high[0] | high[1] << 8 | high[2] << 16, 1000 * id, counts[id], 0);
		tiles.add(id);
	}

	private void remove(int id) {
		tiles.remove(id);
		table.forget(id);
		for (int group = 0; group < Mesh.TRANSLUCENT; group++) {
			all[group / Quads.SIDES] -= counts[id][group];
		}
	}

	private void look(float pitch) {
		look(pitch, 1.2F, 1.78F);
	}

	/** @param width as a multiple of the height */
	private void look(float pitch, float fieldOfView, float width) {
		var matrix = new Matrix4f().perspective(fieldOfView, width, 0.05F, 900).rotateX(pitch).rotateY(random.nextFloat() * 6.3F);
		for (int i = 0; i < 6; i++) {
			planes[i] = matrix.frustumPlane(i, new Vector4f());
		}
	}

	/** @return what {@link SectionsInView} draws of each layer, whose arithmetic is the one of the graphics card */
	private int[] drawn(Vec3 camera, Vector3f eye, SectionsInView.Movement movement, int[] ids) {
		var all = new int[Layer.OPAQUE];
		inView.allow(movement);
		inView.find(ids, ids.length, planes, camera, eye, null, 0);
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			long memory = MemoryUtil.nmemAlloc(Math.max(1, (long) inView.mostDraws(layer) * SectionsInView.COMMAND_BYTES));
			for (int draw = inView.write(layer, memory) - 1; draw >= 0; draw--) {
				all[layer] += MemoryUtil.memGetInt(memory + (long) draw * SectionsInView.COMMAND_BYTES) / 6;
			}
			MemoryUtil.nmemFree(memory);
		}
		return all;
	}

	/**
	 * Between two pictures land comes and goes, the player jumps somewhere else, zooms or changes the size of the window. The list still
	 * has room for the very next one.
	 */
	@Test
	void theyNeverPromiseTooLittle() {
		boolean[] isThere = new boolean[SECTIONS];
		var listing = new QuadLists();
		var layers = new int[Layer.OPAQUE];
		for (int round = 0; round < 600; round++) {
			listing.account(layers, -1);
			for (int i = round % 50 == 0 ? 1500 : random.nextInt(100); i > 0; i--) {
				int id = random.nextInt(SECTIONS);
				if (isThere[id]) {
					remove(id);
				} else {
					add(id);
				}
				isThere[id] = !isThere[id];
			}
			int[] ids = IntStream.range(0, SECTIONS).filter(id -> isThere[id]).toArray();
			System.arraycopy(all, 0, layers, 0, layers.length);
			listing.account(layers, 1);
			look(random.nextFloat() * 3 - 1.5F, 0.05F + random.nextFloat() * 2, 0.3F + random.nextFloat() * 3);
			double range = round % 7 == 0 ? 2000 : 400;
			var camera = new Vec3((random.nextDouble() - 0.5) * range, random.nextDouble() * 400 - 80, (random.nextDouble() - 0.5) * range);
			var eye = new Vector3f(random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F);
			var movement = round % 3 == 0 ? movement(random.nextFloat(), random.nextFloat() / 4) : STILL;
			int[] most = tiles.most(planes, camera, eye, movement, 0);
			listing.expect(most, round * QuadLists.PATIENCE / 3);
			listing.renew();
			int[] drawn = drawn(camera, eye, movement, ids);
			for (int layer = 0; layer < Layer.OPAQUE; layer++) {
				assertTrue(drawn[layer] <= most[layer], drawn[layer] + " quads instead of at most " + most[layer]);
				int room = listing.starts[layer + 1] - listing.starts[layer];
				assertTrue(drawn[layer] <= room, drawn[layer] + " quads and room for " + room);
			}
		}
	}

	/** Otherwise nobody would save anything. */
	@Test
	void mostOfTheWorldIsOutOfView() {
		for (int id = 0; id < SECTIONS; id++) {
			add(id);
		}
		long sum = 0;
		for (int turn = 0; turn < 60; turn++) {
			look(0.2F);
			sum += Arrays.stream(tiles.most(planes, new Vec3(5, 100, 5), new Vector3f(), STILL, 0)).sum();
		}
		assertTrue(sum / 60 < 0.3 * Arrays.stream(all).sum(), sum / 60 + " of " + Arrays.stream(all).sum());
	}

	@Test
	void nothingIsLeftOfThoseThatWent() {
		for (int id = 0; id < SECTIONS; id++) {
			add(id);
		}
		// All of them face an eye that far away in every direction
		var everywhere = movement(100_000, 0);
		look(0);
		assertArrayEquals(all, tiles.most(planes, Vec3.ZERO, new Vector3f(), everywhere, 0));
		for (int id = 0; id < SECTIONS; id++) {
			remove(id);
			tiles.remove(id);
		}
		assertArrayEquals(new int[Layer.OPAQUE], tiles.most(planes, Vec3.ZERO, new Vector3f(), everywhere, 0));
	}

	/** What a shader pack shifts by some pixels is farther beside its place the farther away it is. */
	@Test
	void aShiftedPictureNeedsMore() {
		for (int id = 0; id < SECTIONS; id++) {
			add(id);
		}
		look(0);
		int still = Arrays.stream(tiles.most(planes, Vec3.ZERO, new Vector3f(), STILL, 0)).sum();
		int shifted = Arrays.stream(tiles.most(planes, Vec3.ZERO, new Vector3f(), STILL, 0.5F)).sum();
		assertTrue(shifted > still, shifted + " and " + still);
	}
}
