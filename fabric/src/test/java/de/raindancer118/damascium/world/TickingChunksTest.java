package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Chunks that come, tick, get finished, stop ticking and go, against a walk through all of them like Minecraft's. */
class TickingChunksTest {
	private static final class Chunk {
		private final int name;
		private long number;
		private boolean ticks;
		private String content;
		/** Since when nobody has heard of it. */
		private boolean isNew;

		private Chunk(int name) {
			this.name = name;
		}
	}

	@Test
	void findsWhatAWalkThroughAllFinds() {
		for (int seed = 0; seed < 200; seed++) {
			var random = new Random(seed);
			var all = new LinkedHashMap<Integer, Chunk>();
			var roster = new TickingChunks<Chunk, String>(chunk -> chunk.content);
			long number = 0;
			int most = 0;
			for (int tick = 0; tick < 200; tick++) {
				for (int i = random.nextInt(20); i > 0; i--) {
					int name = random.nextInt(300);
					var chunk = all.get(name);
					if (chunk == null) {
						chunk = new Chunk(name);
						chunk.number = number++;
						all.put(name, chunk);
					} else if (chunk.ticks && random.nextInt(3) == 0) {
						if (!chunk.isNew) {
							chunk.isNew = true;
							roster.markChanged(chunk.number);
						}
					} else if (chunk.ticks) {
						if (chunk.content == null && random.nextBoolean()) {
							chunk.content = name + " in tick " + tick;
						} else if (random.nextInt(4) == 0) {
							chunk.ticks = false;
							chunk.content = null;
							chunk.isNew = false;
							roster.remove(chunk.number);
						}
					} else if (random.nextInt(4) == 0) {
						// Whoever comes back has to line up at the end
						all.remove(name);
					} else {
						chunk.ticks = true;
						roster.add(chunk.number, name, -name, chunk);
					}
				}
				var expected = new ArrayList<String>();
				for (var chunk : all.values()) {
					if (chunk.ticks && chunk.content != null) {
						expected.add(chunk.content);
					}
				}
				var called = roster.list();
				assertEquals(expected, called, "seed " + seed + ", tick " + tick);
				most = Math.max(most, called.size());
				for (int i = 0; i < called.size(); i++) {
					int name = Integer.parseInt(called.get(i).split(" ")[0]);
					assertEquals(name, roster.xs()[i]);
					assertEquals(-name, roster.zs()[i]);
				}
				// Minecraft shuffles it
				if (random.nextBoolean()) {
					called.clear();
					roster.invalidate();
				}
				var news = new ArrayList<String>();
				var nothingNew = new HashSet<String>();
				for (var chunk : all.values()) {
					if (chunk.ticks && chunk.content != null) {
						(chunk.isNew ? news : nothingNew).add(chunk.content);
						chunk.isNew = false;
					}
				}
				var heard = new ArrayList<String>();
				roster.forEachChanged(heard::add);
				assertEquals(heard.size(), new HashSet<>(heard).size(), "somebody twice");
				// Whoever told, left and came back is asked for nothing, and has nothing to say
				heard.removeAll(nothingNew);
				assertEquals(news, heard, "seed " + seed + ", tick " + tick);
			}
			assertTrue(most > 30, "only " + most);
		}
	}

	/** Whoever leaves while the tick is running is still in its list. */
	@Test
	void hearsThoseWhoLeaveMeanwhile() {
		var roster = new TickingChunks<String, String>(name -> name);
		for (int i = 0; i < 3; i++) {
			roster.add(i, i, 0, "" + i);
		}
		roster.list();
		roster.markChanged(2);
		roster.markChanged(0);
		roster.remove(0);
		var heard = new ArrayList<String>();
		roster.forEachChanged(heard::add);
		assertEquals(List.of("0", "2"), heard);
		assertEquals(List.of("1", "2"), roster.list());
		roster.forEachChanged(name -> {
			throw new AssertionError(name);
		});
	}

	@Test
	void asksOnlyUntilItIsThere() {
		int[] asked = {0};
		var roster = new TickingChunks<String, String>(name -> ++asked[0] < 3 ? null : name);
		roster.add(7, 0, 0, "a");
		for (int i = 0; i < 10; i++) {
			assertEquals(i < 2 ? 0 : 1, roster.list().size());
		}
		assertEquals(3, asked[0]);
	}
}
