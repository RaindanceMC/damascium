package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Lemma 32 of docs/PROOF.md. */
class SectionIdsTest {
	private final SectionIds ids = new SectionIds();

	private Section movedIn(int slot) {
		var section = new Section(slot, slot, 0, 0);
		ids.assign(section);
		return section;
	}

	@Test
	void numbersStayAsSmallAsTheyCan() {
		var sections = new ArrayList<Section>();
		for (int i = 0; i < 1000; i++) {
			sections.add(movedIn(i));
			assertEquals(i, sections.get(i).id);
		}
		ids.release(sections.get(3));
		ids.release(sections.get(7));
		ids.reuseReleased();
		assertEquals(Set.of(3, 7), Set.of(movedIn(2000).id, movedIn(2001).id));
		assertEquals(1000, movedIn(2002).id);
		assertEquals(1001, ids.limit());
	}

	/** The old list still names it, and would draw the new section in its place. */
	@Test
	void nobodyMovesInBeforeTheNextList() {
		var gone = movedIn(0);
		int id = gone.id;
		ids.release(gone);
		assertEquals(-1, gone.id);
		assertNull(ids.get(id));
		assertEquals(id + 1, movedIn(1).id);
		ids.reuseReleased();
		assertNull(ids.get(id));
		var next = movedIn(2);
		assertEquals(id, next.id);
		assertSame(next, ids.get(id));
	}

	@Test
	void everyListKeepsItsMeaning() {
		var random = new Random(5);
		var all = new Section[300];
		int[] listed = {};
		var meant = new HashMap<Integer, Section>();
		for (int i = 0; i < 100_000; i++) {
			int slot = random.nextInt(all.length);
			if (all[slot] == null) {
				all[slot] = movedIn(slot);
			} else if (random.nextInt(3) == 0) {
				ids.release(all[slot]);
				all[slot] = null;
			}
			for (int id : random.nextInt(50) == 0 ? listed : new int[0]) {
				assertTrue(ids.get(id) == null || ids.get(id) == meant.get(id));
			}
			if (random.nextInt(100) == 0) {
				int[] slots = random.ints(0, all.length).distinct().limit(all.length).filter(at -> all[at] != null).toArray();
				listed = SectionIds.of(slots, all);
				ids.reuseReleased();
				meant.clear();
				for (int j = 0; j < slots.length; j++) {
					meant.put(listed[j], all[slots[j]]);
				}
				assertEquals(slots.length, meant.size());
			}
		}
		assertTrue(ids.limit() < 500, "up to " + ids.limit());
	}

	@Test
	void knowsHowFarAsManyColumnsReach() {
		// Everything up to 20 chunks away, two sections of each column
		int width = 64;
		for (int x = -20; x <= 20; x++) {
			for (int z = -20; z <= 20; z++) {
				if (x * x + z * z <= 400) {
					movedIn(((z + 32) * width + x + 32) * 24 + 3);
					movedIn(((z + 32) * width + x + 32) * 24 + 9);
				}
			}
		}
		assertEquals(20, ids.radius(24), 1);
	}

	@Test
	void homesComeInTheOrderOfTheSlots() {
		var all = new Section[] {null, movedIn(1), null, movedIn(3)};
		assertArrayEquals(new int[] {1, 0}, SectionIds.of(new int[] {3, 1}, all));
		assertEquals(List.of(), List.of(new Integer[SectionIds.of(new int[0], all).length]));
	}
}
