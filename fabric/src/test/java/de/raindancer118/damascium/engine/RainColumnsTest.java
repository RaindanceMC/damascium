package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class RainColumnsTest {
	private static final Matrix4f VIEW = new Matrix4f().setPerspective(1.2F, 16 / 9F, 0.05F, 512).rotateX(0.3F).rotateY(2.1F);

	private record Curtain(float x0, float z0, float x1, float z1, float top, float bottom, float u, float vTop, float vBottom, int color,
			int light) {
		void write(long at) {
			corner(at, x0, top, z0, u, vTop);
			corner(at + 28, x1, top, z1, u + 1, vTop);
			corner(at + 56, x1, bottom, z1, u + 1, vBottom);
			corner(at + 84, x0, bottom, z0, u, vBottom);
		}

		private void corner(long at, float x, float y, float z, float u, float v) {
			MemoryUtil.memPutFloat(at, x);
			MemoryUtil.memPutFloat(at + 4, y);
			MemoryUtil.memPutFloat(at + 8, z);
			MemoryUtil.memPutFloat(at + 12, u);
			MemoryUtil.memPutFloat(at + 16, v);
			MemoryUtil.memPutInt(at + 20, color);
			MemoryUtil.memPutInt(at + 24, light);
		}
	}

	private static Curtain random(Random random, boolean snow) {
		float x = random.nextInt(21) - 10 - random.nextFloat();
		float z = random.nextInt(21) - 10 - random.nextFloat();
		double angle = random.nextDouble() * Math.PI * 2;
		float sideX = (float) Math.cos(angle) / 2;
		float sideZ = (float) Math.sin(angle) / 2;
		float bottom = random.nextInt(20) - 10 - random.nextFloat();
		int height = 1 + random.nextInt(20);
		float v = (random.nextInt(400) - 64) * 0.25F - random.nextFloat() * 32;
		return new Curtain(x - sideX, z - sideZ, x + sideX, z + sideZ, bottom + height, bottom, snow ? random.nextFloat() * 300 - 100 : 0,
				v, v + height * 0.25F, random.nextInt(), random.nextInt(16) << 4 | random.nextInt(16) << 20);
	}

	private static boolean isInView(float x, float y, float z) {
		var at = VIEW.transform(new Vector4f(x, y, z, 1));
		return Math.abs(at.x) <= at.w && Math.abs(at.y) <= at.w && Math.abs(at.z) <= at.w;
	}

	/** Lemma 35: whatever can be seen of a curtain is in exactly one entry, at the same place of the picture. */
	@Test
	void everyVisiblePlaceIsInOneEntry() {
		var random = new Random(4);
		long mesh = MemoryUtil.nmemAlloc(112);
		long entries = MemoryUtil.nmemAlloc(RainColumns.most(1));
		int seen = 0;
		for (int round = 0; round < 20_000; round++) {
			var curtain = random(random, round % 2 == 0);
			curtain.write(mesh);
			int count = RainColumns.read(mesh, 1, VIEW, entries);
			assertTrue(count >= 0 && (long) count * RainColumns.BYTES <= RainColumns.most(1), count + " entries");
			for (int i = 0; i < 20; i++) {
				float across = random.nextFloat();
				float down = random.nextFloat();
				float x = curtain.x0 + (curtain.x1 - curtain.x0) * across;
				float y = curtain.top + (curtain.bottom - curtain.top) * down;
				float z = curtain.z0 + (curtain.z1 - curtain.z0) * across;
				if (!isInView(x, y, z)) {
					continue;
				}
				seen++;
				double u = curtain.u + across;
				double v = curtain.vTop + (curtain.vBottom - (double) curtain.vTop) * down;
				int found = 0;
				for (int entry = 0; entry < count; entry++) {
					long at = entries + (long) entry * RainColumns.BYTES;
					double entryU = value(at, 8) + (value(at, 9) - value(at, 8)) * across;
					double entryV = value(at, 3) + (value(at, 7) - value(at, 3)) * down;
					if (entryU >= value(at, 10) && entryU < value(at, 10) + 1 && entryV >= value(at, 11) && entryV < value(at, 11) + 1) {
						found++;
						assertEquals(u - Math.floor(u), entryU - value(at, 10), 1e-3);
						assertEquals(v - Math.floor(v), entryV - value(at, 11), 1e-3);
						assertEquals(curtain.x0, value(at, 0));
						assertEquals(curtain.top, value(at, 1));
						assertEquals(curtain.z0, value(at, 2));
						assertEquals(curtain.x1, value(at, 4));
						assertEquals(curtain.bottom, value(at, 5));
						assertEquals(curtain.z1, value(at, 6));
						assertEquals(curtain.color, MemoryUtil.memGetInt(at + 48));
						assertEquals(curtain.light, MemoryUtil.memGetInt(at + 52));
					}
				}
				// Where two tiles meet, rounding decides
				if (Math.abs(u - Math.rint(u)) > 1e-3 && Math.abs(v - Math.rint(v)) > 1e-3) {
					assertEquals(1, found, curtain + " at " + across + " " + down);
				}
			}
		}
		assertTrue(seen > 10_000, seen + " places in view");
		MemoryUtil.nmemFree(mesh);
		MemoryUtil.nmemFree(entries);
	}

	/** What Minecraft does not even write for a column has no entry either. */
	@Test
	void aColumnOutOfViewHasNoCurtainInView() {
		var random = new Random(9);
		long mesh = MemoryUtil.nmemAlloc(112);
		long entries = MemoryUtil.nmemAlloc(RainColumns.most(1));
		int left = 0;
		for (int round = 0; round < 50_000; round++) {
			var curtain = random(random, false);
			curtain.write(mesh);
			int count = RainColumns.read(mesh, 1, VIEW, entries);
			if (!RainColumns.isInView((curtain.x0 + curtain.x1) / 2, (curtain.z0 + curtain.z1) / 2, curtain.bottom, curtain.top)) {
				left++;
				assertEquals(0, count, curtain::toString);
			}
		}
		assertTrue(left > 20_000, left + " columns left out");
		MemoryUtil.nmemFree(mesh);
		MemoryUtil.nmemFree(entries);
	}

	private static float value(long entry, int index) {
		return MemoryUtil.memGetFloat(entry + 4L * index);
	}

	@Test
	void whatIsBehindTheCameraHasNone() {
		long mesh = MemoryUtil.nmemAlloc(112);
		long entries = MemoryUtil.nmemAlloc(RainColumns.most(1));
		var forward = VIEW.positiveZ(new Vector3f()).negate();
		new Curtain(-forward.x * 9 - 0.5F, -forward.z * 9, -forward.x * 9 + 0.5F, -forward.z * 9, 3, -3, 0, 0, 1.5F, -1, 0).write(mesh);
		assertEquals(0, RainColumns.read(mesh, 1, VIEW, entries));
		MemoryUtil.nmemFree(mesh);
		MemoryUtil.nmemFree(entries);
	}

	/** Minecraft divides by the distance to the middle of the columns, and there it is 0. */
	@Test
	void theColumnAroundTheCameraHasNoneAndTheOthersStay() {
		long mesh = MemoryUtil.nmemAlloc(336);
		long entries = MemoryUtil.nmemAlloc(RainColumns.most(3));
		var forward = VIEW.positiveZ(new Vector3f()).negate();
		var visible = new Curtain(forward.x * 9 - 0.5F, forward.z * 9, forward.x * 9 + 0.5F, forward.z * 9, 3, -3, 0, 0, 1, -1, 0);
		visible.write(mesh);
		new Curtain(Float.NaN, Float.NaN, Float.NaN, Float.NaN, 3, -3, 0, 0, 1, -1, 0).write(mesh + 112);
		visible.write(mesh + 224);
		assertEquals(2, RainColumns.read(mesh, 3, VIEW, entries));
		assertEquals(visible.x0, value(entries + RainColumns.BYTES, 0));
		MemoryUtil.nmemFree(mesh);
		MemoryUtil.nmemFree(entries);
	}

	@Test
	void anotherShapeIsLeftToMinecraft() {
		long mesh = MemoryUtil.nmemAlloc(224);
		long entries = MemoryUtil.nmemAlloc(RainColumns.most(2));
		var curtain = random(new Random(2), false);
		for (int broken = 0; broken < 28; broken++) {
			curtain.write(mesh);
			curtain.write(mesh + 112);
			assertTrue(RainColumns.read(mesh, 2, VIEW, entries) >= 0);
			int corner = broken / 7;
			int part = broken % 7;
			long at = mesh + 112 + 28 * corner + 4 * part;
			MemoryUtil.memPutInt(at, MemoryUtil.memGetInt(at) + 1);
			boolean isStillOne = RainColumns.read(mesh, 2, VIEW, entries) >= 0;
			assertFalse(isStillOne, "corner " + corner + " part " + part);
		}
		MemoryUtil.nmemFree(mesh);
		MemoryUtil.nmemFree(entries);
	}
}
