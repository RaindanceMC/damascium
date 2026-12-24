package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.Directives;
import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ShadowTest {
	private static final Vec3 CAMERA = new Vec3(100, 70, -300);
	private final Directives directives = new Directives();

	private boolean hasShadow(double x, double y, double z) {
		return Shadow.entityRange(directives, CAMERA).intersects(AABB.ofSize(CAMERA.add(x, y, z), 1, 1, 1));
	}

	@Test
	void entitiesOnlyThrowAShadowAsFarAsThePackWants() {
		directives.shadowDistance = 192;
		directives.shadowDistanceRenderMul = 1;
		directives.entityShadowDistanceMul = 0.125F;
		assertTrue(hasShadow(0, 0, 0));
		assertTrue(hasShadow(24.4, -24.4, 24.4), "one that reaches into the range counts");
		assertFalse(hasShadow(24.6, 0, 0));
		assertFalse(hasShadow(0, 24.6, 0));
		assertFalse(hasShadow(0, 0, -24.6));
	}

	@Test
	void withoutALimitAllOfThemDo() {
		assertTrue(hasShadow(5000, 0, 0));
		directives.entityShadowDistanceMul = 0.125F;
		assertTrue(hasShadow(5000, 0, 0), "a part of no limit is none either");
		directives.shadowDistanceRenderMul = 1;
		directives.entityShadowDistanceMul = 1;
		assertTrue(hasShadow(5000, 0, 0), "like the terrain, which the map itself ends");
	}

	/** Complementary fades the shadows of entities out with the larger one of these two distances. */
	@Test
	void nothingIsMissingInsideOfTheDistance() {
		directives.shadowDistance = 128;
		directives.shadowDistanceRenderMul = 1;
		directives.entityShadowDistanceMul = 0.25F;
		var random = new Random(4);
		int inside = 0;
		for (int i = 0; i < 10000; i++) {
			double x = random.nextDouble() * 100 - 50;
			double y = random.nextDouble() * 100 - 50;
			double z = random.nextDouble() * 100 - 50;
			if (Math.max(Math.hypot(x, z), Math.abs(y)) <= 32) {
				inside++;
				assertTrue(hasShadow(x, y, z));
			}
		}
		assertEquals(0.2, inside / 10000.0, 0.05);
	}
}
