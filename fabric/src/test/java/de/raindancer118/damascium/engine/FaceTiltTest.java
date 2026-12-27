package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class FaceTiltTest {
	private static final float SECTION = 16;
	private static final int[] SAME = {7, 7, 7, 7};

	private final Random random = new Random(41);

	/** The corners of a face that looks along an axis, counterclockwise seen from its front. */
	private Vector3f[] face(int axis, boolean isPositive) {
		float plane = random.nextInt(17);
		float a = random.nextInt(16);
		float b = random.nextInt(16);
		float width = 1 + random.nextInt(4);
		float height = 1 + random.nextInt(4);
		var corners = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			int turned = isPositive ? i : 3 - i;
			var corner = new Vector3f();
			corner.setComponent(axis, plane);
			corner.setComponent((axis + 1) % 3, a + (turned == 1 || turned == 2 ? width : 0));
			corner.setComponent((axis + 2) % 3, b + (turned >= 2 ? height : 0));
			corners[i] = corner;
		}
		return corners;
	}

	private Vector3f[] move(Vector3f[] corners, float most) {
		var moved = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			moved[i] = new Vector3f(shift(most), shift(most), shift(most)).add(corners[i]);
		}
		return moved;
	}

	private float shift(float most) {
		return most * (2 * random.nextFloat() - 1);
	}

	/** The rule of cull.csh. */
	private static boolean mayGo(int axis, boolean isPositive, Vector3f low, Vector3f high, Vector3f eye, float tilt) {
		float beside = 0;
		for (int other = axis + 1; other < axis + 3; other++) {
			int i = other % 3;
			beside += Math.max(Math.abs(low.get(i) - eye.get(i)), Math.abs(high.get(i) - eye.get(i)));
		}
		return isPositive ? low.get(axis) >= eye.get(axis) + tilt * beside : high.get(axis) <= eye.get(axis) - tilt * beside;
	}

	private static boolean showsFront(Vector3f a, Vector3f b, Vector3f c, Vector3f eye) {
		var normal = b.sub(a, new Vector3f()).cross(c.sub(a, new Vector3f()));
		return normal.normalize().dot(eye.sub(a, new Vector3f())) > 1E-3F;
	}

	@Test
	void noFrontIsOnASideThatMayGo() {
		int gone = 0;
		int wrongWithoutTilt = 0;
		for (int i = 0; i < 300_000; i++) {
			int axis = random.nextInt(3);
			boolean isPositive = random.nextBoolean();
			float most = random.nextFloat() * 0.15F;
			var before = face(axis, isPositive);
			var after = move(before, most);
			float tilt = FaceTilt.of(before, after);
			var low = new Vector3f(-most);
			var high = new Vector3f(SECTION + 4 + most);
			var eye = new Vector3f(shift(120), shift(120), shift(120));
			// Close to the plane of the side is where it matters
			eye.setComponent(axis, (isPositive ? low : high).get(axis) + shift(12));
			boolean showsFront = showsFront(after[0], after[1], after[2], eye) || showsFront(after[2], after[3], after[0], eye);
			if (mayGo(axis, isPositive, low, high, eye, tilt)) {
				gone++;
				assertFalse(showsFront, () -> "tilt " + tilt + " seen from " + eye);
			}
			wrongWithoutTilt += showsFront && mayGo(axis, isPositive, low, high, eye, 0) ? 1 : 0;
		}
		assertTrue(gone > 10_000, "hardly any side may go: " + gone);
		assertTrue(wrongWithoutTilt > 100, "nothing to prove: " + wrongWithoutTilt);
	}

	@Test
	void aFaceThatStaysHasNoTilt() {
		for (int axis = 0; axis < 3; axis++) {
			var face = face(axis, random.nextBoolean());
			assertEquals(0, FaceTilt.of(face, face));
		}
	}

	@Test
	void aFaceThatIsTurnedAroundHasMoreThanAny() {
		var up = face(1, true);
		var down = new Vector3f[] {up[3], up[2], up[1], up[0]};
		assertEquals(Float.POSITIVE_INFINITY, FaceTilt.of(up, down));
	}

	@Test
	void slantedFacesDoNotCount() {
		var face = face(0, true);
		face[1].x += 1;
		face[2].x += 1;
		assertTrue(FaceTilt.of(face, face) < 0);
	}

	/** Lava that flows down into one corner. The first half of its surface is flat. */
	@Test
	void facesWithOneLowerCornerDoNotCount() {
		for (int i = 0; i < 4; i++) {
			var face = face(1, true);
			face[i].y -= 0.6F;
			assertTrue(FaceTilt.of(face, face) < 0, "corner " + i);
		}
	}

	/** The side of lava that ends in a tip. */
	@Test
	void halfAFaceCountsByTheOtherHalf() {
		for (int i = 0; i < 4; i++) {
			var before = face(0, true);
			before[i].set(before[(i + 1) % 4]);
			assertEquals(0, FaceTilt.of(before, before), "corner " + i);
			var after = move(before, 0.02F);
			after[i].set(after[(i + 1) % 4]);
			float tilt = FaceTilt.of(before, after);
			assertTrue(tilt > 0 && tilt < 0.2F, "corner " + i + ": " + tilt);
		}
	}

	private static void write(ByteBuffer samples, int place, int[] quads, int layer, Vector3f[] before, Vector3f[] after) {
		for (int i = 0; i < 4; i++) {
			int at = place * FaceTilt.QUAD_BYTES + i * FaceTilt.CORNER_BYTES;
			before[i].get(at, samples);
			samples.putInt(at + 12, name(quads[i], layer));
			after[i].get(at + 16, samples);
			samples.putInt(at + 28, name(quads[i], layer));
		}
	}

	private static int name(int quad, int layer) {
		return quad << 2 | layer + 1;
	}

	private static ByteBuffer samples() {
		return ByteBuffer.allocateDirect(FaceTilt.BYTES).order(ByteOrder.nativeOrder());
	}

	/** Enough faces of the first layer to know about it. */
	private void readEnough(FaceTilt into, float tilt) {
		var samples = samples();
		for (int place = 0; place < FaceTilt.QUADS; place++) {
			write(samples, place, SAME, 0, tilt);
		}
		for (int i = 0; i <= FaceTilt.KINDS; i++) {
			into.read(samples, 1);
		}
	}

	private void write(ByteBuffer samples, int place, int[] quads, int layer, float tilt) {
		var face = face(1, true);
		var moved = new Vector3f[] {face[0], face[1], new Vector3f(0, tilt * face[2].distance(face[1]), 0).add(face[2]),
			new Vector3f(0, tilt * face[3].distance(face[0]), 0).add(face[3])};
		write(samples, place, quads, layer, face, moved);
	}

	@Test
	void everyLayerHasItsOwnAndCountsBeforeItTells() {
		var tilt = new FaceTilt();
		var samples = samples();
		for (int place = 0; place < FaceTilt.QUADS; place++) {
			write(samples, place, SAME, place % 2, 0.1F);
		}
		// Quads next to each other often look the same way, so many of them say nothing about those whose turn is later. The first answer
		// is a surprise and does not count
		for (int i = 0; i <= FaceTilt.KINDS + 1; i++) {
			assertTrue(tilt.of(0) > 1E3, "tells after " + i);
			tilt.read(samples, 3);
		}
		assertEquals(0.15, tilt.of(0), 0.005);
		assertEquals(0.15, tilt.of(1), 0.005);
		assertTrue(tilt.of(2) > 1E3, "nothing of this layer was there");
		tilt.read(samples(), 3);
		assertEquals(0.15, tilt.of(0), 0.005);

		tilt.restart(true);
		for (int i = 0; i < FaceTilt.PATIENCE; i++) {
			tilt.read(samples, 3);
		}
		assertTrue(tilt.of(0) > 1E3, "nobody sees what a geometry shader does");
		tilt.restart(false);
		assertTrue(tilt.of(0) > 1E3, "the new pack may turn them further");
	}

	/** Stone never asks for a place, and neither does anything else that no pack moves. */
	@Test
	void aLayerThatStaysIsKnownAfterAWhile() {
		var tilt = new FaceTilt();
		for (int i = 0; i < FaceTilt.PATIENCE; i++) {
			assertTrue(tilt.of(0) > 1E3, "tells after " + i);
			tilt.read(samples(), 1);
		}
		assertTrue(tilt.of(0) < 0.005, "" + tilt.of(0));
		assertTrue(tilt.of(1) > 1E3, "was never in the picture");
	}

	/** A single tree in a desert. */
	@Test
	void fewThatMoveAreEnoughAfterAWhile() {
		var tilt = new FaceTilt();
		var samples = samples();
		write(samples, 9, SAME, 0, 0.08F);
		for (int i = 0; i <= FaceTilt.PATIENCE; i++) {
			tilt.read(samples, 1);
		}
		assertEquals(0.12, tilt.of(0), 0.005);
	}

	@Test
	void aSurpriseBeginsAnew() {
		var tilt = new FaceTilt();
		for (int i = 0; i < FaceTilt.PATIENCE; i++) {
			tilt.read(samples(), 1);
		}
		var samples = samples();
		write(samples, 3, SAME, 0, 0.1F);
		tilt.read(samples, 1);
		assertTrue(tilt.of(0) > 1E3, "there may be more of them");
		readEnough(tilt, 0.12F);
		assertEquals(0.18, tilt.of(0), 0.005);
	}

	/** One corner may be from the quad that had the place before. */
	@Test
	void cornersOfDifferentQuadsAreNoFace() {
		var tilt = new FaceTilt();
		var samples = samples();
		var up = face(1, true);
		var down = new Vector3f[] {up[3], up[2], up[1], up[0]};
		for (int place = 0; place < FaceTilt.QUADS; place++) {
			write(samples, place, new int[] {7, 7, 8, 7}, 0, up, down);
		}
		tilt.read(samples, 1);
		readEnough(tilt, 0);
		assertTrue(tilt.of(0) < 0.01, "counted what is none: " + tilt.of(0));
	}

	/** Or from the same quad in an earlier frame, when the camera was somewhere else. */
	@Test
	void cornersOfDifferentFramesAreNoFace() {
		var tilt = new FaceTilt();
		var samples = samples();
		for (int place = 0; place < FaceTilt.QUADS; place++) {
			write(samples, place, new int[] {7, 7, 7 | 1 << 27, 7}, 0, face(1, true), face(0, true));
		}
		tilt.read(samples, 1);
		readEnough(tilt, 0);
		assertTrue(tilt.of(0) < 0.01, "counted what is none: " + tilt.of(0));
	}

	/** Of each corner, one quad may have written the first half last and the other one the second. */
	@Test
	void halvesOfDifferentQuadsAreNoFace() {
		var tilt = new FaceTilt();
		var samples = samples();
		for (int place = 0; place < FaceTilt.QUADS; place++) {
			write(samples, place, SAME, 0, face(1, true), face(0, true));
			for (int i = 0; i < 4; i++) {
				samples.putInt(place * FaceTilt.QUAD_BYTES + i * FaceTilt.CORNER_BYTES + 28, name(8, 0));
			}
		}
		tilt.read(samples, 1);
		readEnough(tilt, 0);
		assertTrue(tilt.of(0) < 0.01, "counted what is none: " + tilt.of(0));
	}

	@Test
	void theShaderHasTheSamePlaces() {
		var text = ShaderTexts.read("feedback.glsl");
		assertTrue(text.contains("damascium_places = " + FaceTilt.PLACES + "u"));
		assertTrue(text.contains("damascium_kinds = " + FaceTilt.KINDS + "u"));
	}
}
