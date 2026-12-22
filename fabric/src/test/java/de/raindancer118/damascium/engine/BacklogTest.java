package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BacklogTest {
	private final int[] reach = {5, 3, 8, 1, 9, 2};
	private final boolean[] dirty = new boolean[10];
	private final Backlog backlog = new Backlog();

	@Test
	void nearOnesComeFirst() {
		change(1, 2, 3, 8);
		assertEquals(List.of(3, 8, 1, 2), visited(10));
		assertEquals(4, backlog.size());
	}

	@Test
	void whatIsDoneDoesNotComeBack() {
		change(1, 2, 3, 8);
		visited(10);
		dirty[8] = false;
		assertEquals(List.of(3, 1, 2), visited(10));
		assertEquals(3, backlog.size());
	}

	@Test
	void whoeverStopsEarlyFindsTheRestTheNextTime() {
		change(1, 2, 3, 8);
		assertFalse(backlog.each(reach, slot -> dirty[slot], slot -> dirty[slot] = false));
		assertEquals(List.of(8, 1, 2), visited(10));
	}

	@Test
	void nothingLeftIsNothingLeft() {
		assertTrue(backlog.each(reach, slot -> dirty[slot], slot -> true));
		assertEquals(0, backlog.size());
	}

	/** The same sections in the same order as looking through everything in reach each time. */
	@Test
	void nothingIsForgotten() {
		var random = new Random(4);
		for (int round = 0; round < 2000; round++) {
			for (int i = random.nextInt(3); i > 0; i--) {
				change(random.nextInt(10));
			}
			var expected = IntStream.of(reach).filter(slot -> dirty[slot]).boxed().toList();
			int most = random.nextInt(5);
			var visited = visited(most);
			assertEquals(expected.subList(0, Math.min(expected.size(), most + 1)), visited);
			visited.forEach(slot -> dirty[slot] = random.nextBoolean());
		}
	}

	private void change(int... slots) {
		for (int slot : slots) {
			dirty[slot] = true;
		}
		backlog.changed();
	}

	private List<Integer> visited(int most) {
		var visited = new IntArrayList();
		backlog.each(reach, slot -> dirty[slot], slot -> {
			visited.add(slot);
			return visited.size() <= most;
		});
		return visited;
	}
}
