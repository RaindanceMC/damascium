package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class IdleSavingTest {
	private static final long[] CHUNKS = LongStream.range(0, 50).toArray();

	/**
	 * @param all for each tick: y if the search has the time to see everything, n if only a few, o if the time is up once the tick is over,
	 * - if it already was in the middle of it
	 */
	private static String run(IdleSaving pause, String all) {
		var ran = new StringBuilder();
		for (char seesAll : all.toCharArray()) {
			var seen = new LongArrayList();
			pause.tick(seesAll != '-');
			pause.saveChanged(() -> CHUNKS, chunk -> !seen.add(chunk), () -> seesAll == 'y' || seesAll == 'n' && seen.size() < 10);
			ran.append(seen.isEmpty() ? '.' : 'x');
		}
		return ran.toString();
	}

	@Test
	void restsOnlyAfterItHasSeenEverything() {
		assertEquals("x....x....x", run(new IdleSaving(), "yyyyyyyyyyy"));
		assertEquals("xxxx....xx", run(new IdleSaving(), "nnnynnnnnn"));
		assertEquals("xxxxx....x", run(new IdleSaving(), "nnnnnnnnnn"));
	}

	/** Minecraft searches in the middle of the tick, and there even a server that is always too slow may have some time left. */
	@Test
	void alsoSavesIfEveryTickTakesTooLong() {
		assertEquals("....x........x", run(new IdleSaving(), "oooooooooooooo"));
		assertEquals(".......", run(new IdleSaving(), "-------"));
		assertEquals("...x........x", run(new IdleSaving(), "oooyooooooooo"));
	}

	@Test
	void savesNoMoreThanMinecraftAtOnce() {
		var saved = new LongArrayList();
		var pause = new IdleSaving();
		pause.tick(true);
		pause.saveChanged(() -> CHUNKS, chunk -> chunk % 2 == 1 && saved.add(chunk), () -> true);
		assertArrayEquals(LongStream.range(0, 20).map(i -> 2 * i + 1).toArray(), saved.toLongArray());
	}

	@Test
	void searchesOnlyAfterATickThatWouldHave() {
		var seen = new LongArrayList();
		var pause = new IdleSaving();
		pause.saveChanged(() -> CHUNKS, seen::add, () -> true);
		assertEquals(0, seen.size());
		pause.tick(true);
		pause.saveChanged(() -> CHUNKS, seen::add, () -> true);
		pause.saveChanged(() -> CHUNKS, seen::add, () -> true);
		assertEquals(20, seen.size());
	}

	/** Even if the time is never enough to see all of them at once, and however many change. */
	@Test
	void comesToEveryChunkInTime() {
		var all = LongStream.range(0, 80_500).toArray();
		var changed = new LongOpenHashSet(all);
		var pause = new IdleSaving();
		int ticks = 0;
		int[] seen = new int[1];
		for (; !changed.isEmpty(); ticks++) {
			int before = seen[0];
			pause.tick(true);
			pause.saveChanged(() -> all, chunk -> {
				seen[0]++;
				return changed.remove(chunk) && chunk > 80_000;
			}, () -> true);
			assertTrue(seen[0] - before <= IdleSaving.MAX_SEARCHED_PER_TICK);
		}
		// 80 ticks for those that need nothing, and 20 at once of the 499 others
		assertEquals(81 + 25 - 1, ticks);
	}
}
