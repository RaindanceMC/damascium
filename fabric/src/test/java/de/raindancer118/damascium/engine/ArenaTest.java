package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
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
		var arena = Arena.of(1_100_001, false, most);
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
				taken.add(new int[] {start, length});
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
					taken.add(new int[] {start, length});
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
		assertEquals(1 << 20, Arena.of(0, false, most).capacity());
		assertEquals((1 << 20) + 32, Arena.of((1 << 20) + 1, false, most).capacity());
		assertEquals(1 << 17, Arena.of(0, true, most).capacity());
		assertEquals(300_000, Arena.of(300_000, true, most).capacity());
		assertEquals(1 << 24, Arena.of(1e12F, true, most).capacity(), "nobody asked yet whether there is room for more");
		assertEquals(1 << 24, Arena.of(1e12F, false, most).capacity());
		assertEquals(64, Arena.of(1e12F, false, 64).capacity());
	}

	/** Shaders cannot read behind the end, so there it has to stop. */
	@Test
	void growsUpToTheLimit() {
		int most = 1 << 23;
		assertEquals(1024 + (1 << 17), Arena.grown(1024, 10, true, most));
		assertEquals((1 << 21) + (1 << 17), Arena.grown(1 << 21, 10, true, most));
		assertEquals(6_400_000 + 200_000, Arena.grown(6_400_000, 10, true, most));
		assertEquals(1024 + 512, Arena.grown(1024, 10, false, most));
		assertEquals(1024 + 200_000, Arena.grown(1024, 200_000, true, most));
		assertEquals(most, Arena.grown(most - 64, 10, false, most));
		assertEquals(most, Arena.grown(most, 10, true, most));
		var arena = new Arena(most);
		assertEquals(0, arena.take(most));
		arena.grow(Arena.grown(most, 32, true, most));
		assertEquals(-1, arena.take(32));
		arena.give(0, most);
		assertEquals(0, arena.take(most));
	}

	/** Memory behind the last section goes back once there is much of it. A little stays, so not every new section makes it grow. */
	@Test
	void shrinksToWhatIsNeeded() {
		int spare = 1 << 14;
		var arena = new Arena(4_000_000);
		int first = arena.take(1_000_000);
		int second = arena.take(1_000_000);
		assertEquals(2_000_000 + spare, arena.enough());
		arena.shrink(arena.enough());
		assertEquals(2_000_000 + spare, arena.capacity());
		assertEquals(arena.capacity(), arena.enough());
		assertEquals(2_000_000, arena.take(spare));
		assertEquals(-1, arena.take(1));
		assertEquals(arena.capacity(), arena.enough());
		// In the middle nothing can be given back
		arena.give(first, 1_000_000);
		assertEquals(arena.capacity(), arena.enough());
		assertEquals(first, arena.take(1_000_000));
		arena.give(second, 1_000_000);
		assertEquals(arena.capacity(), arena.enough());
		assertEquals(second, arena.take(1_000_000));
		// Only behind the last one
		arena.give(2_000_000, spare);
		arena.give(second, 1_000_000);
		assertEquals(1_000_000 + spare, arena.enough());
	}

	/** Once shrunk, it neither shrinks again nor grows for the same content. */
	@Test
	void neverShrinksAndGrowsInTurns() {
		var random = new Random(118);
		for (int round = 0; round < 2000; round++) {
			int used = Quads.whole(random.nextInt(8_000_000));
			var arena = new Arena(Quads.whole(used + 1 + random.nextInt(8_000_000)));
			if (used > 0) {
				arena.take(used);
			}
			int step = Math.max(used / 32, 1 << 17);
			int enough = arena.enough();
			assertEquals(enough, Quads.whole(enough));
			if (enough == arena.capacity()) {
				assertTrue(enough - used <= step / 4 + Quads.BLOCK);
				continue;
			}
			arena.shrink(enough);
			assertEquals(enough, arena.enough());
			assertEquals(used, arena.take(step / 8 / Quads.BLOCK * Quads.BLOCK));
		}
	}

	/** Somebody walks through the world: what is behind goes, what is ahead comes, and all of it has memory as long as it is there. */
	@Test
	void whatIsInUseHasMemoryAndLittleElseDoes() {
		var random = new Random(26);
		int unit = 1 << 12;
		int part = 1 << 14;
		var arena = Arena.of(0, true, 1 << 26);
		var memory = new BitSet();
		memory.set(0, arena.capacity() / unit);
		var taken = new ArrayDeque<int[]>();
		double sum = 0;
		int checks = 0;
		for (int turn = 0; turn < 20_000; turn++) {
			int wanted = turn / 2000 % 2 == 0 ? 300 : 40;
			while (taken.size() > wanted) {
				var range = random.nextInt(4) == 0 ? taken.pollLast() : taken.poll();
				arena.give(range[0], range[1]);
			}
			int length = unit * (1 + random.nextInt(random.nextInt(8) == 0 ? 100 : 12));
			int start = arena.take(length);
			if (start < 0) {
				int before = arena.capacity();
				arena.grow(Arena.grown(before, length, true, 1 << 26));
				memory.set(before / unit, arena.capacity() / unit);
				start = arena.take(length);
			}
			arena.settle(start, length, (from, count) -> memory.set(from / unit, (from + count) / unit));
			taken.add(new int[] {start, length});
			if (random.nextInt(3) == 0) {
				int enough = arena.enough();
				arena.shrink(enough);
				int end = Math.ceilDiv(enough, unit);
				memory.clear(end, Math.max(end, memory.length()));
				arena.vacate((from, count) -> {
					assertEquals(0, from % part);
					assertEquals(0, count % part);
					memory.clear(from / unit, (from + count) / unit);
				});
				sum += memory.cardinality() * (double) unit / arena.used();
				checks++;
				for (var range : taken) {
					assertTrue(memory.nextClearBit(range[0] / unit) >= (range[0] + range[1]) / unit, "somebody lives there");
				}
			}
		}
		assertEquals(1.07, sum / checks, 0.02, "all memory per memory in use");
	}

	/** Whoever jumps far away keeps many of the largest tiles, and what goes lies between them. So those at the end move to the gaps. */
	@Test
	void afterAJumpLittleIsEmptyBetweenWhatStays() {
		var random = new Random(27);
		var arena = Arena.of(0, true, 1 << 26);
		var taken = new TreeMap<Integer, Integer>();
		for (int jump = 0; jump < 8; jump++) {
			var old = new TreeMap<>(taken).entrySet();
			for (int i = 0; i < 1000; i++) {
				int length = Quads.whole(1 + random.nextInt(i % 3 == 0 ? 25_000 : 6_000));
				int start = arena.take(length);
				if (start < 0) {
					arena.grow(Arena.grown(arena.capacity(), length, true, 1 << 26));
					start = arena.take(length);
				}
				arena.settle(start, length, (from, count) -> {});
				assertNull(taken.put(start, length));
			}
			for (var range : old) {
				if (random.nextInt(4) > 0) {
					taken.remove(range.getKey());
					arena.give(range.getKey(), range.getValue());
				}
			}
			int moved = 0;
			arena.shrink(arena.enough());
			arena.vacate((from, count) -> {});
			for (Map.Entry<Integer, Integer> last; (last = moving(arena, taken)) != null;) {
				moved += last.getValue();
				arena.give(last.getKey(), last.getValue());
				arena.shrink(arena.enough());
				arena.vacate((from, count) -> {});
			}
			assertTrue(arena.capacity() - arena.vacant() < 1.14 * arena.used(), "almost all memory is in use");
			assertTrue(moved < 0.5 * arena.used(), "most stay where they are");
		}
	}

	private static Map.Entry<Integer, Integer> moving(Arena arena, TreeMap<Integer, Integer> taken) {
		if (arena.isSparse()) {
			for (int from : taken.descendingKeySet()) {
				int length = taken.get(from);
				int start = arena.takeBefore(from, length);
				if (start >= 0) {
					taken.remove(from);
					taken.put(start, length);
					return Map.entry(from, length);
				}
			}
		}
		return null;
	}

	/** A bit stays empty, so that not everything that comes has to wait for memory. */
	@Test
	void emptyPartsInTheMiddleGoBackOnceThereAreMany() {
		int step = 1 << 17;
		var arena = new Arena(100 * step);
		var gone = new ArrayList<String>();
		Arena.Ranges note = (start, length) -> gone.add(start / (double) step + "+" + length / (double) step);
		int first = arena.take(30 * step + 32);
		arena.take(3 * step);
		int second = arena.take(20 * step);
		arena.take(47 * step - 32);
		arena.vacate(note);
		assertEquals(List.of(), gone);
		arena.give(first, 3 * step);
		arena.vacate(note);
		assertEquals(List.of(), gone, "an eighth may be empty");
		arena.give(second, 20 * step);
		arena.vacate(note);
		// 23 are empty and 77 in use, of which a 16th is more than four
		assertEquals(List.of("33.125+18.125"), gone);
		gone.clear();
		arena.vacate(note);
		assertEquals(List.of(), gone, "it is gone already");
		assertEquals(second, arena.take(4 * step));
		arena.settle(second, 4 * step, note);
		assertEquals(List.of("33.125+4.0"), gone, "what begins before it touches a part more");
	}

	/** The driver stops for a moment to get memory. */
	@Test
	void whatComesGoesWhereThereIsMemory() {
		int step = 1 << 17;
		var arena = new Arena(100 * step);
		int first = arena.take(20 * step);
		arena.take(step);
		int second = arena.take(30 * step);
		arena.take(49 * step);
		arena.give(first, 20 * step);
		arena.vacate((start, length) -> {});
		arena.give(second, 30 * step);
		assertEquals(second, arena.take(18 * step), "the first one is shorter, but has hardly any");
		assertEquals(first, arena.take(18 * step), "better than nothing");
	}
}
