package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class FrustumCacheTest {
	/** The same answers as without it, for a camera that turns and walks and sometimes stands still. */
	@Test
	void saysWhatTheFrustumSays() {
		var random = new Random(3);
		var grid = ReachTest.grid(Grid.READY, Grid.OPEN);
		var cache = new FrustumCache(grid);
		var camera = Vec3.ZERO;
		var view = new Matrix4f();
		int inside = 0;
		for (int frame = 0; frame < 200; frame++) {
			if (random.nextInt(3) > 0) {
				view.rotationXYZ(random.nextFloat(-1.5F, 1.5F), random.nextFloat(6.3F), 0);
			}
			if (random.nextInt(3) == 0) {
				camera = new Vec3(100 * 16 + random.nextDouble(-90, 90), random.nextDouble(-64, 320),
						-50 * 16 + random.nextDouble(-90, 90));
			}
			var projection = new Matrix4f().setPerspective(1.2F, 1.8F, 0.05F, 400);
			var frustum = new Frustum(view, projection);
			frustum.prepare(camera.x, camera.y, camera.z);
			cache.begin(camera, projection.mul(view, new Matrix4f()));
			for (int i = 0; i < 300; i++) {
				int slot = random.nextInt(grid.slots());
				boolean isInside = frustum.isVisible(grid.box(slot));
				assertEquals(isInside, cache.contains(slot, frustum));
				inside += isInside ? 1 : 0;
			}
		}
		assertTrue(inside > 5_000 && inside < 40_000, inside + " in view");
	}
}
