package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** See docs/PROOF.md, lemmas 46 and 48. */
class QuadShapesTest {
	private static final float[] SIXTEENTHS = {0, 0.0625F, 0.5F, 0.8F / 16, 15.2F / 16, 1};

	/** A quad like those of blocks: few forms and colours, any brightness and any usual light. */
	private static int[] usual(Random random) {
		int x = random.nextInt(16);
		int y = random.nextInt(16);
		int z = random.nextInt(16);
		int color = random.nextInt(4) == 0 ? 0xFFFFFF : 0x306090 + random.nextInt(50);
		float low = SIXTEENTHS[random.nextInt(3)];
		float high = SIXTEENTHS[3 + random.nextInt(3)];
		int[] quad = new int[Quads.INTS];
		for (int i = 0; i < 4; i++) {
			float across = i == 0 || i == 3 ? low : high;
			float up = i < 2 ? low : high;
			int light = 4 * random.nextInt(61) | 4 * random.nextInt(61) << 16;
			Quads.corner(quad, i * Quads.CORNER_INTS, x + across, y + up, z + low, color | 1 + random.nextInt(255) << 24, across / 32,
					up / 32, light);
		}
		return quad;
	}

	private static void comesBack(QuadShapes shapes, int[] quads) {
		int[] packed = shapes.pack(quads, quads.length / Quads.INTS, new QuadShapes.Room());
		assertArrayEquals(quads, Unpacked.quads(packed, shapes));
		boxesEnclose(quads, packed, shapes);
	}

	/** Where the test for hidden quads looks. It may look at too much, but only for quads that no block has. */
	private static void boxesEnclose(int[] quads, int[] packed, QuadShapes shapes) {
		int[] boxes = Unpacked.boxes(shapes);
		for (int i = 0; i < quads.length / Quads.INTS; i++) {
			int at = i * Quads.INTS;
			int low = Quads.low(quads, at);
			int high = Quads.high(quads, at);
			int[] box = Unpacked.box(packed[i], boxes);
			if (isPoint(quads, at)) {
				assertTrue(box == null || box[1] == Unpacked.EVERYWHERE);
			} else if (box[1] == Unpacked.EVERYWHERE) {
				assertTrue((packed[i] >>> 12 & QuadShapes.MOST) == QuadShapes.MOST || isLarge(low, high));
			} else {
				assertEquals(low, box[0]);
				assertEquals(high, box[1]);
			}
		}
	}

	private static boolean isPoint(int[] quad, int at) {
		return IntStream.of(4, 8, 12).allMatch(i -> quad[at] == quad[at + i] && (quad[at + 1] ^ quad[at + 1 + i]) << 16 == 0);
	}

	/** Eight blocks or more. */
	private static boolean isLarge(int low, int high) {
		return IntStream.of(0, 10, 20).anyMatch(axis -> (high >> axis & 1023) - (low >> axis & 1023) >= 256);
	}

	@Test
	void usualQuadsShareShapes() {
		var random = new Random(1);
		var shapes = new QuadShapes();
		for (int i = 0; i < 20_000; i++) {
			int[] quad = usual(random);
			comesBack(shapes, quad);
		}
		assertTrue(shapes.shapes() <= 9, () -> shapes.shapes() + " shapes");
		assertEquals(51, shapes.colors());
	}

	/** Models of mods may do anything. */
	@Test
	void anyNumbersComeBack() {
		var random = new Random(2);
		var shapes = new QuadShapes();
		comesBack(shapes, random.ints(5_000 * Quads.INTS).toArray());
		int[] mixed = IntStream.range(0, 5_000).flatMap(i -> {
			int[] quad = usual(random);
			quad[random.nextInt(Quads.INTS)] ^= 1 << random.nextInt(32);
			return IntStream.of(quad);
		}).toArray();
		comesBack(shapes, mixed);
		comesBack(shapes, new int[3 * Quads.INTS]);
	}

	@Test
	void twoSidesInOneComeBack() {
		var random = new Random(3);
		var shapes = new QuadShapes();
		for (int i = 0; i < 5_000; i++) {
			int[] quad = usual(random);
			int color = quad[2];
			quad[2] = color & 0xFFFFFF;
			quad[6] = color >>> 24;
			quad[10] = 0;
			quad[14] = 0;
			assertTrue(QuadPairs.isPair(quad, 0));
			comesBack(shapes, quad);
		}
		assertTrue(shapes.shapes() <= 9);
		// Only the first corner is lit, that is no pair
		int[] quad = usual(random);
		for (int corner = 6; corner < Quads.INTS; corner += Quads.CORNER_INTS) {
			quad[corner] &= 0xFFFFFF;
		}
		assertFalse(QuadPairs.isPair(quad, 0));
		comesBack(shapes, quad);
	}

	/** Reaching out of the section to all sides. */
	@Test
	void farCornersComeBack() {
		var shapes = new QuadShapes();
		int[] quad = new int[Quads.INTS];
		for (int first = 0; first <= 0xFFFF; first += 4099) {
			for (int second = 0; second <= 0xFFFF; second += 4093) {
				for (int i = 0; i < 4; i++) {
					quad[i * 4] = (i < 2 ? first : second) | (i % 2 == 0 ? second : first) << 16;
					quad[i * 4 + 1] = first;
					quad[i * 4 + 2] = -1;
				}
				comesBack(shapes, quad);
			}
		}
	}

	/** Stairs in a cave have light of all kinds, and it must not make shapes of its own. */
	@Test
	void whiteOnesTakeAnyLight() {
		var random = new Random(4);
		var shapes = new QuadShapes();
		for (int i = 0; i < 5_000; i++) {
			int[] quad = usual(random);
			for (int corner = 0; corner < Quads.INTS; corner += Quads.CORNER_INTS) {
				quad[corner + 1] ^= random.nextInt(1 << 16) << 16;
				quad[corner + 2] |= 0xFFFFFF;
			}
			comesBack(shapes, quad);
		}
		assertTrue(shapes.shapes() <= 9);
	}

	/** The number of a shape has 19 bits next to the light. */
	@Test
	void moreShapesThanBits() {
		var shapes = new QuadShapes();
		var room = new QuadShapes.Room();
		int[] quads = new int[1024 * Quads.INTS];
		int next = 0;
		while (next <= QuadShapes.MOST) {
			for (int i = 0; i < 1024; i++) {
				quads[i * Quads.INTS + 3] = next++;
			}
			shapes.pack(quads, 1024, room);
		}
		assertEquals(QuadShapes.MOST + 1, shapes.shapes());
		int[] some = new int[5 * Quads.INTS];
		some[3] = next - 1;
		some[Quads.INTS + 3] = next;
		some[2 * Quads.INTS + 3] = 5;
		some[3 * Quads.INTS + 2] = -1;
		some[4 * Quads.INTS + 3] = next - 2;
		comesBack(shapes, some);
	}

	/** Whoever finds a number can read what it stands for, whichever thread added it. */
	@Test
	void manyThreadsAgree() {
		var shapes = new QuadShapes();
		IntStream.range(0, 64).parallel().forEach(thread -> {
			var random = new Random(thread % 4);
			var room = new QuadShapes.Room();
			for (int round = 0; round < 50; round++) {
				int[] quads = IntStream.range(0, 32).flatMap(i -> {
					int[] quad = usual(random);
					quad[3] = random.nextInt(3_000);
					return IntStream.of(quad);
				}).toArray();
				assertArrayEquals(quads, Unpacked.quads(shapes.pack(quads, 32, room), shapes));
			}
		});
		assertTrue(shapes.shapes() <= 4 * 50 * 32);
	}
}
