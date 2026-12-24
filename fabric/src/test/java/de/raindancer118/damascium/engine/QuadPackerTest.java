package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class QuadPackerTest {
	private static final int GAP = -1;

	/** Quads that carry their number in the UV and in the mark, so they can be told apart. */
	private record Group(int[] quads, int[] boxes, int[] marks, int count) {
		static Group of(int[]... all) {
			var group = new Group(new int[(all.length + 1) * Quads.INTS], new int[2 * all.length + 2], new int[all.length + 1], all.length);
			for (int i = 0; i < all.length; i++) {
				all[i][3] = i;
				System.arraycopy(all[i], 0, group.quads, i * Quads.INTS, Quads.INTS);
				group.boxes[2 * i] = Quads.low(all[i], 0);
				group.boxes[2 * i + 1] = Quads.high(all[i], 0);
				group.marks[i] = 1000 + i;
			}
			return group;
		}
	}

	private static int[] flat(float x, float height, float z) {
		return QuadsTest.quad(x, height, z, x, height, z + 1, x + 1, height, z + 1, x + 1, height, z);
	}

	/** One quad after the other, in the plainest way: sort, then put a gap before everything that would cross a border. */
	private static int[] expected(Group group, int side, int before) {
		var order = IntStream.range(0, group.count).boxed();
		if (side != Quads.ANY) {
			var byPlane = Comparator.<Integer>comparingInt(i -> Quads.plane(group.quads, i * Quads.INTS, side));
			order = order.sorted(side > Quads.ANY ? byPlane.reversed() : byPlane);
		}
		int[] sorted = order.mapToInt(i -> i).toArray();
		var places = IntStream.builder();
		int length = before;
		for (int i = 0; i < sorted.length;) {
			int size = 1;
			while (i + size < sorted.length && Quads.samePlace(group.quads, sorted[i] * Quads.INTS, sorted[i + size] * Quads.INTS, side)) {
				size++;
			}
			int used = length % Quads.BLOCK;
			int gap = size <= Quads.BLOCK && used + size > Quads.BLOCK ? Quads.BLOCK - used : 0;
			if (length - before + gap + sorted.length - i > QuadPacker.MOST) {
				gap = 0;
			}
			for (int k = 0; k < gap; k++) {
				places.add(GAP);
			}
			for (int k = 0; k < size; k++) {
				places.add(sorted[i + k]);
			}
			length += gap + size;
			i += size;
		}
		return places.build().toArray();
	}

	private static int[] check(QuadPacker packer, Group group, int side) {
		int before = packer.length;
		int[] expected = expected(group, side, before);
		assertEquals(expected.length, packer.add(group.quads, group.boxes, group.marks, group.count, side));
		assertEquals(before + expected.length, packer.length);
		for (int i = 0; i < expected.length; i++) {
			int at = (before + i) * Quads.INTS;
			int[] quad = Arrays.copyOfRange(packer.quads, at, at + Quads.INTS);
			int from = expected[i];
			assertArrayEquals(
					from == GAP ? new int[Quads.INTS] : Arrays.copyOfRange(group.quads, from * Quads.INTS, (from + 1) * Quads.INTS), quad,
					"quad " + i);
			assertEquals(from == GAP ? 1 : group.boxes[2 * from], packer.boxes[2 * (before + i)]);
			assertEquals(from == GAP ? 0 : group.boxes[2 * from + 1], packer.boxes[2 * (before + i) + 1]);
			if (from != GAP) {
				assertEquals(group.marks[from], packer.marks[before + i]);
			}
		}
		return expected;
	}

	@Test
	void outerPlanesComeFirstAndKeepTheirOrder() {
		var group = Group.of(flat(0, 3, 0), flat(1, 7, 0), flat(2, 3, 0), flat(3, 5, 0));
		var packer = new QuadPacker();
		packer.start(12, true);
		assertArrayEquals(new int[] {1, 3, 0, 2}, check(packer, group, Quads.UP));
		assertArrayEquals(new int[] {0, 2, 3, 1}, check(packer, group, Quads.DOWN));
		assertArrayEquals(new int[] {0, 1, 2, 3}, check(packer, group, Quads.ANY));
	}

	@Test
	void overlaysOfOneBlockStayTogether() {
		// 31 single quads, then two on the same side of the same block. Those must not end up in different blocks of 32.
		var quads = new int[33][];
		for (int i = 0; i < 33; i++) {
			int at = Math.min(i, 31);
			quads[i] = flat(at % 16, 1, at / 16);
		}
		var packer = new QuadPacker();
		packer.start(33, true);
		int[] places = check(packer, Group.of(quads), Quads.UP);
		assertEquals(34, places.length);
		assertEquals(GAP, places[31]);
		assertEquals(31, places[32]);
	}

	@Test
	void packsLikeThePlainWay() {
		var random = new Random(32);
		var packer = new QuadPacker();
		for (int section = 0; section < 400; section++) {
			var groups = new Group[1 + random.nextInt(8)];
			int[] sides = new int[groups.length];
			int most = 0;
			for (int i = 0; i < groups.length; i++) {
				sides[i] = random.nextInt(Quads.SIDES);
				var quads = new int[random.nextInt(random.nextBoolean() ? 40 : 700)][];
				int planes = 1 + random.nextInt(300);
				for (int k = 0; k < quads.length; k++) {
					// Now and then many in one place, even more than fit into a block of 32
					if (k > 0 && random.nextInt(100) < (section % 4) * 32) {
						quads[k] = quads[k - 1].clone();
						continue;
					}
					float x = random.nextInt(16);
					float height = random.nextInt(planes) / 16F;
					float z = random.nextInt(16);
					quads[k] = switch (sides[i]) {
						case Quads.WEST, Quads.EAST ->
							QuadsTest.quad(height, x, z, height, x, z + 1, height, x + 1, z + 1, height, x + 1, z);
						case Quads.NORTH, Quads.SOUTH ->
							QuadsTest.quad(x, z, height, x, z + 1, height, x + 1, z + 1, height, x + 1, z, height);
						default -> flat(x, height, z);
					};
				}
				groups[i] = Group.of(quads);
				most += quads.length;
			}
			packer.start(most, true);
			for (int i = 0; i < groups.length; i++) {
				check(packer, groups[i], sides[i]);
			}
		}
	}

	/** The counters on the graphics card only have 16 bits, so gaps have to stop before that. */
	@Test
	void fullGroupsGetNoMoreGaps() {
		var quads = new int[QuadPacker.MOST - 40][];
		for (int i = 0; i < quads.length; i++) {
			quads[i] = flat(i / 3 % 16, 1, i / 48 % 16);
		}
		var packer = new QuadPacker();
		packer.start(quads.length, true);
		assertEquals(QuadPacker.MOST, check(packer, Group.of(quads), Quads.UP).length);
	}
}
