package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class SwarmCornersTest {
	private static final float CLOSE = 2e-3F;

	private final long entry = MemoryUtil.nmemCallocChecked(1, SwarmPainter.BYTES);
	private final long corners = MemoryUtil.nmemAllocChecked(24 * SwarmCorners.BYTES);

	/** @param angles in turns */
	private void put(int mode, float width, float height, float... angles) {
		MemoryUtil.memPutFloat(entry, 1);
		MemoryUtil.memPutFloat(entry + 4, 2);
		MemoryUtil.memPutFloat(entry + 8, 3);
		MemoryUtil.memPutInt(entry + 12, 0xFFFFFFFF);
		MemoryUtil.memPutFloat(entry + 16, 1);
		MemoryUtil.memPutFloat(entry + 20, 2);
		MemoryUtil.memPutFloat(entry + 24, 3);
		MemoryUtil.memPutInt(entry + 28, 0x00FF0F0F | mode << 24);
		MemoryUtil.memPutLong(entry + 32, 0xFFFF_FFFF_0000_0000L);
		for (int i = 0; i < 2; i++) {
			MemoryUtil.memPutShort(entry + 40 + 4 * i, (short) (width * 65535 / SwarmPainter.LARGEST));
			MemoryUtil.memPutShort(entry + 42 + 4 * i, (short) (height * 65535 / SwarmPainter.LARGEST));
			for (int angle = 0; angle < angles.length; angle++) {
				MemoryUtil.memPutShort(entry + 48 + 6 * i + 2 * angle, (short) (int) (angles[angle] * 65536));
			}
		}
	}

	private Vector3f corner(int index) {
		long at = corners + (long) index * SwarmCorners.BYTES;
		return new Vector3f(MemoryUtil.memGetFloat(at), MemoryUtil.memGetFloat(at + 4), MemoryUtil.memGetFloat(at + 8));
	}

	private static void assertClose(Vector3f wanted, Vector3f got) {
		assertTrue(wanted.distance(got) < CLOSE, wanted + " " + got);
	}

	@Test
	void turnsLikeAMatrix() {
		var random = new Random(1);
		for (int i = 0; i < 100; i++) {
			float yaw = random.nextFloat();
			float pitch = random.nextFloat();
			float roll = random.nextFloat();
			put(1, 0.5F, 0.25F, yaw, pitch, roll);
			SwarmCorners.write(entry, 1, false, new Matrix4f(), 10, 0, 0, 0.5F, corners);
			var turned = new Matrix4f().translate(11, 2, 3).rotateYXZ(yaw * 6.2831853F, pitch * 6.2831853F, roll * 6.2831853F);
			assertClose(turned.transformPosition(new Vector3f(-0.5F, 0.25F, 0)), corner(0));
			assertClose(turned.transformPosition(new Vector3f(-0.5F, -0.25F, 0)), corner(1));
			assertClose(turned.transformPosition(new Vector3f(0.5F, -0.25F, 0)), corner(2));
			assertClose(turned.transformPosition(new Vector3f(0.5F, 0.25F, 0)), corner(3));
		}
	}

	@Test
	void facesTheCamera() {
		var view = new Matrix4f().rotationXYZ(0.7F, 2, 0);
		put(0, 0.5F, 0.5F, 0, 0, 0);
		SwarmCorners.write(entry, 1, false, view, 0, 0, 0, 1, corners);
		var middle = view.transformPosition(new Vector3f(1, 2, 3));
		assertClose(new Vector3f(middle).add(-0.5F, 0.5F, 0), view.transformPosition(corner(0)));
		assertClose(new Vector3f(middle).add(0.5F, -0.5F, 0), view.transformPosition(corner(2)));
	}

	@Test
	void aCubeHasSixSidesAroundItsMiddle() {
		put(1, 0.5F, 0.5F, 0.1F, 0.2F, 0.3F);
		SwarmCorners.write(entry, 1, true, new Matrix4f(), 0, 0, 0, 0, corners);
		var all = new Vector3f();
		for (int side = 0; side < 6; side++) {
			var middle = corner(4 * side).add(corner(4 * side + 2)).mul(0.5F);
			assertEquals(0.5F, middle.distance(1, 2, 3), CLOSE, "side " + side);
			assertEquals(1, corner(4 * side).distance(corner(4 * side + 1)), CLOSE);
			assertEquals(1, corner(4 * side + 1).distance(corner(4 * side + 2)), CLOSE);
			all.add(middle);
		}
		assertClose(new Vector3f(6, 12, 18), all);
	}

	/** From nearly once around to a bit further is a small step, not almost a whole turn back. */
	@Test
	void goesTheShortWayAround() {
		put(1, 0.5F, 0.5F, 0.95F, 0, 0);
		MemoryUtil.memPutShort(entry + 54, (short) (int) (0.05F * 65536));
		SwarmCorners.write(entry, 1, false, new Matrix4f(), 0, 0, 0, 0.5F, corners);
		assertClose(new Vector3f(0.5F, 2.5F, 3), corner(0));
	}
}
