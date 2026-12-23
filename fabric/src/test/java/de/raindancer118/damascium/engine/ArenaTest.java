package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ArenaTest {
	@Test
	void freedNeighboursBecomeOneRange() {
		var arena = new Arena(30);
		int a = arena.take(10);
		int b = arena.take(10);
		int c = arena.take(10);
		assertEquals(-1, arena.take(1));
		arena.give(a, 10);
		arena.give(c, 10);
		assertEquals(-1, arena.take(20));
		arena.give(b, 10);
		assertEquals(0, arena.take(30));
	}

	@Test
	void growingExtendsTheLastFreeRange() {
		var arena = new Arena(10);
		arena.take(6);
		arena.grow(20);
		assertEquals(6, arena.take(14));
		assertEquals(20, arena.used());
	}

	/** Old cards find out from the number of a vertex to which block it belongs. */
	@Test
	void wholeBlocksStartWhereBlocksStart() {
		var random = new Random(2);
		int most = 1 << 22;
		var arena = Arena.of(1_100_001, most);
		var taken = new ArrayList<int[]>();
		for (int i = 0; i < 20_000; i++) {
			if (random.nextInt(5) < 3) {
				int length = Quads.whole(1 + random.nextInt(5_000));
				int start = arena.take(length);
				if (start < 0) {
					arena.grow(Arena.grown(arena.capacity(), length, random.nextBoolean(), most));
					continue;
				}
				assertEquals(0, start % Quads.BLOCK);
				taken.add(new int[]{start, length});
			} else if (!taken.isEmpty()) {
				var range = taken.remove(random.nextInt(taken.size()));
				arena.give(range[0], range[1]);
			}
		}
		assertEquals(0, arena.capacity() % Quads.BLOCK);
	}

	@Test
	void rangesNeverOverlap() {
		var random = new Random(1);
		var arena = new Arena(10_000);
		var taken = new ArrayList<int[]>();
		var used = new BitSet();
		for (int i = 0; i < 20_000; i++) {
			if (random.nextInt(5) < 3) {
				int length = 1 + random.nextInt(200);
				int start = arena.take(length);
				if (start >= 0) {
					assertFalse(used.get(start, start + length).cardinality() > 0);
					used.set(start, start + length);
					taken.add(new int[]{start, length});
				}
			} else if (!taken.isEmpty()) {
				var range = taken.remove(random.nextInt(taken.size()));
				used.clear(range[0], range[0] + range[1]);
				arena.give(range[0], range[1]);
			}
			assertEquals(used.cardinality(), arena.used());
		}
		taken.forEach(range -> arena.give(range[0], range[1]));
		assertEquals(0, arena.take(10_000));
	}

	/** The last world may have been much denser than this one is large. */
	@Test
	void startsWithinTheLimit() {
		int most = 1 << 25;
		assertEquals(1 << 20, Arena.of(0, most).capacity());
		assertEquals((1 << 20) + 32, Arena.of((1 << 20) + 1, most).capacity());
		assertEquals(most, Arena.of(1e12F, most).capacity());
		assertEquals(64, Arena.of(1e12F, 64).capacity());
	}

	/** Shaders cannot read behind the end, so there it has to stop. */
	@Test
	void growsUpToTheLimit() {
		int most = 1 << 20;
		assertEquals(1024 + 64, Arena.grown(1024, 10, true, most));
		assertEquals(1024 + 512, Arena.grown(1024, 10, false, most));
		assertEquals(1024 + 5024, Arena.grown(1024, 5000, true, most));
		assertEquals(most, Arena.grown(most - 64, 10, false, most));
		assertEquals(most, Arena.grown(most, 10, true, most));
		var arena = new Arena(most);
		assertEquals(0, arena.take(most));
		arena.grow(Arena.grown(most, 32, true, most));
		assertEquals(-1, arena.take(32));
		arena.give(0, most);
		assertEquals(0, arena.take(most));
	}
}
