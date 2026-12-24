package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class PauseTest {
	private static final long[] CHUNKS = LongStream.range(0, 50).toArray();

	/** @param all whether the search of this tick has the time to see everything */
	private static String run(Pause pause, String all) {
		var ran = new StringBuilder();
		for (char seesAll : all.toCharArray()) {
			var seen = new LongArrayList();
			pause.tick();
			pause.search(() -> CHUNKS, chunk -> !seen.add(chunk), () -> seesAll == 'y' || seen.size() < 10);
			ran.append(seen.isEmpty() ? '.' : 'x');
		}
		return ran.toString();
	}

	@Test
	void restsOnlyAfterItHasSeenEverything() {
		assertEquals("x....x....x", run(new Pause(), "yyyyyyyyyyy"));
		assertEquals("xxxx....xx", run(new Pause(), "nnnynnnnnn"));
		assertEquals("xxxxx....x", run(new Pause(), "nnnnnnnnnn"));
	}

	@Test
	void savesNoMoreThanMinecraftAtOnce() {
		var saved = new LongArrayList();
		var pause = new Pause();
		pause.tick();
		pause.search(() -> CHUNKS, chunk -> chunk % 2 == 1 && saved.add(chunk), () -> true);
		assertArrayEquals(LongStream.range(0, 20).map(i -> 2 * i + 1).toArray(), saved.toLongArray());
	}

	@Test
	void searchesOnlyAfterATickThatWouldHave() {
		var seen = new LongArrayList();
		var pause = new Pause();
		pause.search(() -> CHUNKS, seen::add, () -> true);
		assertEquals(0, seen.size());
		pause.tick();
		pause.search(() -> CHUNKS, seen::add, () -> true);
		pause.search(() -> CHUNKS, seen::add, () -> true);
		assertEquals(20, seen.size());
	}

	/** Even if the time is never enough to see all of them at once, and however many change. */
	@Test
	void comesToEveryChunkInTime() {
		var all = LongStream.range(0, 80_500).toArray();
		var changed = new LongOpenHashSet(all);
		var pause = new Pause();
		int ticks = 0;
		int[] seen = new int[1];
		for (; !changed.isEmpty(); ticks++) {
			int before = seen[0];
			pause.tick();
			pause.search(() -> all, chunk -> {
				seen[0]++;
				return changed.remove(chunk) && chunk > 80_000;
			}, () -> true);
			assertTrue(seen[0] - before <= Pause.EACH_TICK);
		}
		// 80 ticks for those that need nothing, and 20 at once of the 499 others
		assertEquals(81 + 25 - 1, ticks);
	}
}
