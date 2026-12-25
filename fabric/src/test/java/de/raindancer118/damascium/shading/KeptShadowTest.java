package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class KeptShadowTest {
	private static final long MILLI = 1_000_000;

	private static Matrix4f light(double degrees) {
		return new Matrix4f().rotateX((float) Math.toRadians(degrees));
	}

	@Test
	void servesTwoPictures() {
		var kept = new KeptShadow(2);
		var fresh = new boolean[5];
		for (int i = 0; i < fresh.length; i++) {
			kept.next(light(40), Vec3.ZERO, i * 5 * MILLI);
			fresh[i] = kept.isFresh();
		}
		assertArrayEquals(new boolean[] {true, false, true, false, true}, fresh);
	}

	@Test
	void isAlwaysNewIfThePackSaysNothing() {
		var kept = new KeptShadow(1);
		for (int i = 0; i < 3; i++) {
			kept.next(light(40), Vec3.ZERO, i);
			assertTrue(kept.isFresh());
		}
	}

	@Test
	void findsThePlaceOnTheOldMap() {
		var kept = new KeptShadow(4);
		var before = new Vec3(1000, 64, -2000);
		var after = before.add(0.3, -0.1, 0.7);
		var thing = new Vec3(1010, 70, -1990);
		var drawn = kept.next(light(40), before, 0).transformPosition(thing.subtract(before).toVector3f());
		var read = kept.next(light(40), after, 5 * MILLI).transformPosition(thing.subtract(after).toVector3f());
		assertFalse(kept.isFresh());
		assertEquals(0, new Vector3f(drawn).sub(read).length(), 1e-5);
	}

	@Test
	void isNewWhenTheOldOneIsOfNoUse() {
		var late = new KeptShadow(4);
		late.next(light(40), Vec3.ZERO, 0);
		late.next(light(40), Vec3.ZERO, 31 * MILLI);
		assertTrue(late.isFresh());

		var far = new KeptShadow(4);
		far.next(light(40), Vec3.ZERO, 0);
		far.next(light(40), new Vec3(3, 0, 0), MILLI);
		assertTrue(far.isFresh());

		var turned = new KeptShadow(4);
		turned.next(light(40), Vec3.ZERO, 0);
		turned.next(light(41), Vec3.ZERO, MILLI);
		assertTrue(turned.isFresh());
	}
}
