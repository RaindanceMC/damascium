package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class FarLightTest {
	private static final float REACH = 128;
	private static final Vector3f[] NORMALS = {new Vector3f(0, -1, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, -1), new Vector3f(0, 0, 1),
		new Vector3f(-1, 0, 0), new Vector3f(1, 0, 0)};

	private final Random random = new Random(7);

	private static FarLight light(Matrix4f view) {
		var projection = new Matrix4f().scaling(1 / REACH, 1 / REACH, 0);
		return new FarLight(view, new FrustumIntersection(projection.mul(view), false), null, FarLight.ENDLESS);
	}

	private static int[] run(int x, int y, int z, int size, int sides) {
		var block = ByteBuffer.allocateDirect(FarQuads.BLOCK_BYTES).order(ByteOrder.nativeOrder());
		block.putInt(x | y << 16).putInt(z | x + size << 16).putInt(y + size | z + size << 16).putInt(sides << 24);
		return FarSight.runs(block.flip());
	}

	@Test
	void onlySidesThatTheLightHitsThrowAShadow() {
		for (int i = 0; i < 1000; i++) {
			var view = new Matrix4f().rotateXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7);
			var light = light(view);
			for (int side = 0; side < NORMALS.length; side++) {
				// The light looks along -z
				float facing = view.transformDirection(NORMALS[side], new Vector3f()).z;
				boolean isLit = light.hits(run(0, 0, 0, 8, 1 << side), FarSight.WORDS, -4, -4, -4);
				if (Math.abs(facing) > 0.002) {
					assertEquals(facing > 0, isLit, () -> "the light is at " + facing);
				}
			}
			assertTrue(light.hits(run(0, 0, 0, 8, 1 << FarQuads.WHOLE | 1), FarSight.WORDS, -4, -4, -4), "nobody knows its sides");
		}
	}

	@Test
	void whatIsBesideTheMapThrowsNone() {
		var view = new Matrix4f().rotateX(1);
		var light = light(view);
		assertFalse(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, REACH + 1, 0, 0));
		assertTrue(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, REACH - 1, 0, 0));
		assertFalse(light.hits(run(0, 0, 0, 8, 0), FarSight.WORDS, 0, 0, 0), "a gap");
		var everywhere = new FarLight(view, null, null, FarLight.ENDLESS);
		assertTrue(everywhere.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, 9 * REACH, 0, 0));
	}

	@Test
	void packsMayWantNoShadowsFromFarAway() {
		var light = new FarLight(new Matrix4f().rotateX(1), null, null, 100);
		assertTrue(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, 99, 0, 0));
		assertTrue(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, 0, 0, -107));
		assertFalse(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, 119, 0, 0));
		assertFalse(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, 0, 0, -127));
	}

	/** The player looks north and the sun is in the south, so it is behind the camera. */
	@Test
	void whatIsBetweenTheLightAndThePictureThrowsAShadowIntoIt() {
		var view = new Matrix4f().rotateX((float) Math.toRadians(45));
		var picture = new Matrix4f().perspective(1, 1, 0.05F, 1000);
		var light = new FarLight(view, null, picture, FarLight.ENDLESS);
		assertTrue(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, -4, -4, -100), "it is in the picture");
		assertTrue(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, -4, 200, 100), "it is on the way to the light");
		assertFalse(light.hits(run(0, 0, 0, 8, 0b111111), FarSight.WORDS, -4, -4, 100), "its shadow falls behind the player");
	}
}
