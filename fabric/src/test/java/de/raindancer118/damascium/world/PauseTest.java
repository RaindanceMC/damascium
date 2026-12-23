package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PauseTest {
	private static final List<Integer> CHUNKS = IntStream.range(0, 50).boxed().toList();

	/** @param all whether the search of this tick has the time to see everything */
	private static String run(Pause pause, String all) {
		var ran = new StringBuilder();
		for (char seesAll : all.toCharArray()) {
			var seen = new ArrayList<Integer>();
			pause.tick();
			pause.search(CHUNKS, chunk -> !seen.add(chunk), () -> seesAll == 'y' || seen.size() < 10);
			ran.append(seen.isEmpty() ? '.' : 'x');
		}
		return ran.toString();
	}

	@Test
	void restsOnlyAfterItHasSeenEverything() {
		assertEquals("x....x....x", run(new Pause(), "yyyyyyyyyyy"));
		assertEquals("xxxx....xx", run(new Pause(), "nnnynnnnnn"));
	}

	@Test
	void savesNoMoreThanMinecraftAtOnce() {
		var saved = new ArrayList<Integer>();
		var pause = new Pause();
		pause.tick();
		pause.search(CHUNKS, chunk -> chunk % 2 == 1 && saved.add(chunk), () -> true);
		assertEquals(IntStream.range(0, 20).map(i -> 2 * i + 1).boxed().toList(), saved);
	}

	@Test
	void searchesOnlyAfterATickThatWouldHave() {
		var seen = new ArrayList<Integer>();
		var pause = new Pause();
		pause.search(CHUNKS, seen::add, () -> true);
		assertEquals(List.of(), seen);
		pause.tick();
		pause.search(CHUNKS, seen::add, () -> true);
		pause.search(CHUNKS, seen::add, () -> true);
		assertEquals(20, seen.size());
	}

	@Test
	void restsLongerTheMoreChunksThereAre() {
		var pause = new Pause();
		var searches = new int[1];
		for (int tick = 0; tick < 162; tick++) {
			pause.tick();
			pause.search(Collections.nCopies(80_500, 0), chunk -> {
				searches[0]++;
				return false;
			}, () -> true);
		}
		assertEquals(2 * 80_500, searches[0]);
	}
}
