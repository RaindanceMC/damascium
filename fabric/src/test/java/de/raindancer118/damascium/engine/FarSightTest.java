package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** The proof is in docs/proof/far.md, 3. */
class FarSightTest {
	/** Less than a run for each side, as in most meshes. */
	private static final int BLOCKS = 187;
	private static final float SEAM = 1 / 40_000F;
	private static final float FINE = 400;

	private final Random random = new Random(42);
	private final FarSight sight = new FarSight();

	/**
	 * @param others how many blocks out of a hundred have a second side in them
	 * @return blocks like those of a mesh: one side after the other, and what is next to each other is close together
	 */
	private ByteBuffer mesh(int size, int others) {
		var blocks = ByteBuffer.allocateDirect(BLOCKS * FarQuads.BLOCK_BYTES).order(ByteOrder.nativeOrder());
		for (int i = 0; i < BLOCKS; i++) {
			int side = i * 6 / BLOCKS;
			int along = i % (BLOCKS / 6);
			int x = along * size * 6 / BLOCKS + random.nextInt(4);
			int y = 60 + random.nextInt(40);
			int z = random.nextInt(size);
			int sides = random.nextInt(20) == 0 ? 0 : 1 << side | (random.nextInt(100) < others ? 1 << random.nextInt(7) : 0);
			blocks.putInt(x | y << 16).putInt(z | x + random.nextInt(9) << 16).putInt(y + random.nextInt(9) | z + random.nextInt(9) << 16)
					.putInt(sides << 24 | 5);
		}
		return blocks.flip();
	}

	private Viewpoint viewpoint() {
		var view = new Matrix4f().rotateX((random.nextFloat() - 0.3F) * 1.5F).rotateY(random.nextFloat() * 7);
		if (random.nextBoolean()) {
			// Somebody is walking
			view.translateLocal(0.1F, -0.2F, 0);
		}
		var projection = new Matrix4f().perspective(1 + random.nextFloat(), 16 / 9F, 0.05F, 5000);
		return new Viewpoint(view, projection,
				new Vec3(random.nextInt(4000) - 2000 + 0.3, 40 + random.nextInt(100), random.nextInt(4000) - 2000.7));
	}

	/** What far.csh and canBeSeen in fartest.glsl ask before they look at the depth. */
	private static boolean shaderShows(ByteBuffer blocks, int at, Vector3f origin, Viewpoint viewpoint, boolean areSheets, float loose,
			float loosePerBlock, float tilt, float grazing) {
		int first = blocks.getInt(at);
		int second = blocks.getInt(at + 4);
		int third = blocks.getInt(at + 8);
		int sides = blocks.getInt(at + 12) >>> 24;
		var matrix = viewpoint.viewProjection(new Matrix4f());
		var push = new Vector3f(1 / 64F);
		var low = new Vector3f(first & 0xFFFF, first >>> 16, second & 0xFFFF).add(origin);
		var high = new Vector3f(second >>> 16, third & 0xFFFF, third >>> 16).add(origin);
		var from = low.sub(push, new Vector3f());
		var to = high.add(push, new Vector3f());
		var reach = reach(from, to, sides);
		var growth = areSheets ? 0.5F + growth(low, high) : 0;
		var wide = new Vector3f(push).add(reach);
		wide.add(new Vector3f(spare(matrix, low.sub(wide, new Vector3f()), high.add(wide, new Vector3f()), loose, loosePerBlock) + growth));
		if (sides == 0 || !isInView(matrix, low.sub(wide, new Vector3f()), high.add(wide, new Vector3f()))) {
			return false;
		}
		float more = spare(matrix, from.sub(reach, new Vector3f()), to.add(reach, new Vector3f()), loose, loosePerBlock);
		from.sub(more, more, more);
		to.add(more, more, more);
		var eye = CameraPrecision.eye(matrix);
		var away = new Vector3f(Math.max(Math.abs(from.x - eye.x), Math.abs(to.x - eye.x)),
				Math.max(Math.abs(from.y - eye.y), Math.abs(to.y - eye.y)), Math.max(Math.abs(from.z - eye.z), Math.abs(to.z - eye.z)));
		int facing = 1 << 6;
		float onEdge = 0.001F + 2 * grazing * away.lengthSquared();
		float edge = onEdge + tilt * (away.x + away.z);
		facing |= (eye.y - edge < to.y ? 1 : 0) | (eye.y + edge > from.y ? 2 : 0);
		edge = onEdge + tilt * (away.x + away.y);
		facing |= (eye.z - edge < to.z ? 4 : 0) | (eye.z + edge > from.z ? 8 : 0);
		edge = onEdge + tilt * (away.y + away.z);
		facing |= (eye.x - edge < to.x ? 16 : 0) | (eye.x + edge > from.x ? 32 : 0);
		return areSheets || (sides & facing) != 0;
	}

	private static Vector3f most(Vector3f from, Vector3f to) {
		return new Vector3f(Math.max(Math.abs(from.x), Math.abs(to.x)), Math.max(Math.abs(from.y), Math.abs(to.y)),
				Math.max(Math.abs(from.z), Math.abs(to.z)));
	}

	private static float growth(Vector3f from, Vector3f to) {
		return Math.max(most(from, to).length() / FINE - 1, 0);
	}

	private static Vector3f reach(Vector3f from, Vector3f to, int sides) {
		var most = most(from, to);
		float away = most.length();
		float[] steep = new float[3];
		int[] both = {0x30, 0x03, 0x0C};
		for (int axis = 0; axis < 3; axis++) {
			float above = Math.max(Math.max(from.get(axis), -to.get(axis)), 1E-3F);
			steep[axis] = (sides & both[axis]) != 0 ? 1 / above : 0;
		}
		var reach = new Vector3f();
		for (int axis = 0; axis < 3; axis++) {
			float steepest = Math.max(steep[(axis + 1) % 3], steep[(axis + 2) % 3]);
			float its = 1.01F * SEAM * away * (float) Math.sqrt(1 + most.get(axis) * most.get(axis) * steepest * steepest);
			reach.setComponent(axis, steepest > 0 ? Math.min(its, away / 64) : 0);
		}
		return reach;
	}

	private static float spare(Matrix4f matrix, Vector3f from, Vector3f to, float loose, float perBlock) {
		var along = matrix.getRow(3, new Vector4f());
		float farthest = along.w + Math.max(along.x * from.x, along.x * to.x) + Math.max(along.y * from.y, along.y * to.y)
				+ Math.max(along.z * from.z, along.z * to.z);
		return loose + perBlock * 1.02F * (Math.max(farthest, 0) + 2 * loose);
	}

	private static boolean isInView(Matrix4f matrix, Vector3f low, Vector3f high) {
		for (int i = 0; i < 6; i++) {
			var plane = matrix.frustumPlane(i, new Vector4f());
			float highest = Math.max(plane.x * low.x, plane.x * high.x) + Math.max(plane.y * low.y, plane.y * high.y)
					+ Math.max(plane.z * low.z, plane.z * high.z) + plane.w;
			if (highest < -0.03F) {
				return false;
			}
		}
		return true;
	}

	@Test
	void theShaderWouldLeaveOutEachBlockAsWell() {
		int leftOut = 0;
		int shown = 0;
		for (int i = 0; i < 4000; i++) {
			var blocks = mesh(64 << random.nextInt(4), 2);
			var runs = FarSight.runs(blocks);
			var viewpoint = viewpoint();
			boolean areSheets = random.nextInt(4) == 0;
			boolean isPack = random.nextBoolean();
			float loose = isPack ? random.nextFloat() : 0;
			float perBlock = isPack ? 0.003F * random.nextFloat() : 0;
			float tilt = isPack ? random.nextFloat() * 0.2F : 0;
			float grazing = CameraPrecision.grazing(1 / 256F, 540, viewpoint.projection().m11());
			sight.look(viewpoint, perBlock, tilt, grazing, FINE);
			// Half of them close to the camera
			int reach = random.nextBoolean() ? 100 : 2000;
			int x = (int) viewpoint.camera().x + random.nextInt(2 * reach) - reach;
			int z = (int) viewpoint.camera().z + random.nextInt(2 * reach) - reach;
			sight.enter(x, -64, z, areSheets, loose);
			var origin = new Vector3f((float) (x - viewpoint.camera().x), (float) (-64 - viewpoint.camera().y),
					(float) (z - viewpoint.camera().z));
			for (int run = 0; run < runs.length; run += FarSight.WORDS) {
				int end = run == 0 || run + FarSight.WORDS == runs.length ? BLOCKS : FarSight.begin(runs, run + FarSight.WORDS);
				if (sight.mayShow(runs, run)) {
					shown++;
					continue;
				}
				leftOut++;
				for (int block = FarSight.begin(runs, run); block < end; block++) {
					assertFalse(shaderShows(blocks, block * FarQuads.BLOCK_BYTES, origin, viewpoint, areSheets, loose, perBlock, tilt,
							grazing),
							"run " + run + " of mesh " + i);
				}
			}
		}
		assertTrue(leftOut > shown, leftOut + " left out, " + shown + " shown");
	}

	@Test
	void mostOfTheLandIsNotLookedAt() {
		var runs = FarSight.runs(mesh(64, 0));
		sight.look(new Viewpoint(new Matrix4f(), new Matrix4f().perspective(1.2F, 16 / 9F, 0.05F, 5000), new Vec3(0, 120, 0)), 0, 0,
				CameraPrecision.grazing(1 / 256F, 1080, 1.46F), FINE);
		int shown = 0;
		int all = 0;
		for (int x = -20; x < 20; x++) {
			for (int z = -20; z < 20; z++) {
				sight.enter(x * 64, -64, z * 64, false, 0);
				for (int run = FarSight.WORDS; run < runs.length; run += FarSight.WORDS) {
					shown += sight.mayShow(runs, run) ? 1 : 0;
					all++;
				}
			}
		}
		assertTrue(shown * 5 < all, shown + " of " + all);
	}

	@Test
	void runsGoOverEachBlockOnce() {
		var blocks = mesh(64, 5);
		var runs = FarSight.runs(blocks);
		assertEquals(0, FarSight.begin(runs, 0));
		assertEquals(0, FarSight.begin(runs, FarSight.WORDS));
		for (int run = FarSight.WORDS; run < runs.length; run += FarSight.WORDS) {
			int begin = FarSight.begin(runs, run);
			int end = run + FarSight.WORDS == runs.length ? BLOCKS : FarSight.begin(runs, run + FarSight.WORDS);
			assertTrue(begin < end && end - begin <= FarSight.RUN);
			for (int block = begin; block < end; block++) {
				assertEquals(runs[run + 3] >>> 24, blocks.getInt(block * FarQuads.BLOCK_BYTES + 12) >>> 24);
			}
		}
	}

	@Test
	void theFirstOneHoldsTheWholeMesh() {
		var blocks = ByteBuffer.allocateDirect(2 * FarQuads.BLOCK_BYTES).order(ByteOrder.nativeOrder());
		blocks.putInt(3 | 70 << 16).putInt(9 | 5 << 16).putInt(71 | 12 << 16).putInt(0x02000007);
		blocks.putInt(1 | 80 << 16).putInt(4 | 4 << 16).putInt(90 | 6 << 16).putInt(0x20000007);
		var runs = FarSight.runs(blocks.flip());
		assertEquals(3 * FarSight.WORDS, runs.length);
		assertEquals(1 | 70 << 16, runs[0]);
		assertEquals(4 | 5 << 16, runs[1]);
		assertEquals(90 | 12 << 16, runs[2]);
		assertEquals(0x22, runs[3] >>> 24);
	}
}
