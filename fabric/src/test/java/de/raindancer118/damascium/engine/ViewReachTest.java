package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** Lemma 25: every section that a line of sight inside of the view passes is met. */
class ViewReachTest {
	private static final int X = 1600;
	private static final int Y = 80;
	private static final int Z = -800;

	private static Vector4f[] planes(Matrix4f matrix) {
		var planes = new Vector4f[6];
		for (int i = 0; i < 6; i++) {
			planes[i] = matrix.frustumPlane(i, new Vector4f());
		}
		return planes;
	}

	private static boolean isInView(Vector4f[] planes, Vector3f point) {
		for (int i = 0; i < 4; i++) {
			if (planes[i].dot(point.x, point.y, point.z, 1) < 0) {
				return false;
			}
		}
		return true;
	}

	@Test
	void everyLineInsideOfTheViewIsFollowed() {
		var random = new Random(25);
		int sections = 0;
		int met = 0;
		int reached = 0;
		for (int world = 0; world < 300; world++) {
			var grid = ReachTest.grid(Grid.READY, Grid.OPEN);
			for (int slot = 0; slot < grid.slots(); slot++) {
				grid.state[slot] = (byte) (random.nextInt(20) == 0 ? Grid.UNKNOWN : random.nextInt(4) == 0 ? Grid.WAITING : Grid.READY);
				grid.sight[slot] = random.nextInt(2) == 0 ? Grid.OPEN : ReachTest.sight(random, 1 + random.nextInt(6));
			}
			var reach = ReachTest.find(grid);
			var glance = new ViewReach(grid);
			for (int view = 0; view < 20; view++) {
				// Right at the border now and then
				double[] in = random.doubles(3, 0, 16)
						.map(place -> random.nextInt(4) == 0 ? Math.round(place / 16) * 15.999 + 0.0005 : place).toArray();
				var eye = new Vector3f(random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F, random.nextFloat() / 5 - 0.1F);
				var camera = new Vec3(X + in[0] - eye.x, Y + in[1] - eye.y, Z + in[2] - eye.z);
				var matrix = new Matrix4f()
						.perspective((float) Math.toRadians(20 + random.nextInt(100)), 0.5F + 2 * random.nextFloat(), 0.05F, 1000)
						.rotateX(random.nextFloat() * 3 - 1.5F).rotateY(random.nextFloat() * 6.3F).translate(-eye.x, -eye.y, -eye.z);
				var planes = planes(matrix);
				assertTrue(reach.isIn(camera.x + eye.x, camera.y + eye.y, camera.z + eye.z));
				assertTrue(glance.look(reach, planes, camera, eye));
				var back = matrix.invert(new Matrix4f());
				for (int line = 0; line < 100; line++) {
					var far = back.transformProject(new Vector3f(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, 0.5F));
					if (!isInView(planes, far)) {
						continue;
					}
					var way = far.sub(eye);
					double[] towards = {way.x, way.y, way.z};
					double[] next = new double[3];
					for (int axis = 0; axis < 3; axis++) {
						next[axis] = (towards[axis] > 0 ? 16 - in[axis] : in[axis]) / 16 / Math.abs(towards[axis]);
					}
					sections += ReachTest.follow(grid, glance::meets, new int[] {X >> 4, Y >> 4, Z >> 4}, towards, next);
				}
				for (int slot = 0; slot < grid.slots(); slot++) {
					reached += reach.isNear(slot) ? 1 : 0;
					met += reach.isNear(slot) && glance.meets(slot) ? 1 : 0;
				}
			}
		}
		assertTrue(sections > 1_000_000, "only " + sections);
		assertTrue(met < reached / 2, met + " of " + reached);
	}

	@Test
	void doesNotFollowWhatLeavesTheView() {
		var grid = ReachTest.grid(Grid.READY, Grid.OPEN);
		// A wall to the east with a window far to the side
		for (int y = grid.bottom; y < grid.bottom + grid.height; y++) {
			for (int z = -56; z <= -44; z++) {
				grid.sight[grid.slot(102, y, z)] = z >= -47 ? Grid.OPEN : 0;
			}
		}
		var reach = ReachTest.find(grid);
		int behind = grid.slot(103, 5, -45);
		assertTrue(reach.isNear(behind));
		var glance = new ViewReach(grid);
		var camera = new Vec3(X + 8, Y + 8, Z + 8);
		var east = new Matrix4f().perspective(1, 1, 0.05F, 1000).rotateY((float) Math.PI / 2);
		assertTrue(glance.look(reach, planes(east), camera, new Vector3f()));
		assertTrue(glance.meets(grid.slot(102, 5, -50)));
		assertFalse(glance.meets(grid.slot(103, 5, -50)));
		assertFalse(glance.meets(behind));
	}

	@Test
	void hasNoAnswerFromOutsideOfTheWorld() {
		var grid = ReachTest.grid(Grid.READY, Grid.OPEN);
		var reach = new Reach(grid).find(100, 60, -50, true, false, null, (x, z) -> true);
		assertFalse(new ViewReach(grid).look(reach, planes(new Matrix4f()), new Vec3(X, 970, Z), new Vector3f()));
	}
}
