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

/** Lemma 32 of docs/PROOF.md */
class SectionIdsTest {
	private final SectionIds homes = new SectionIds();

	private Section movedIn(int slot) {
		var section = new Section(slot, slot, 0, 0);
		homes.moveIn(section);
		return section;
	}

	@Test
	void numbersStayAsSmallAsTheyCan() {
		var sections = new ArrayList<Section>();
		for (int i = 0; i < 1000; i++) {
			sections.add(movedIn(i));
			assertEquals(i, sections.get(i).home);
		}
		homes.moveOut(sections.get(3));
		homes.moveOut(sections.get(7));
		homes.listed();
		assertEquals(Set.of(3, 7), Set.of(movedIn(2000).home, movedIn(2001).home));
		assertEquals(1000, movedIn(2002).home);
		assertEquals(1001, homes.most());
	}

	/** The old list still names it, and would draw the new section in its place. */
	@Test
	void nobodyMovesInBeforeTheNextList() {
		var gone = movedIn(0);
		int home = gone.home;
		homes.moveOut(gone);
		assertEquals(-1, gone.home);
		assertNull(homes.at(home));
		assertEquals(home + 1, movedIn(1).home);
		homes.listed();
		assertNull(homes.at(home));
		var next = movedIn(2);
		assertEquals(home, next.home);
		assertSame(next, homes.at(home));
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
				homes.moveOut(all[slot]);
				all[slot] = null;
			}
			for (int home : random.nextInt(50) == 0 ? listed : new int[0]) {
				assertTrue(homes.at(home) == null || homes.at(home) == meant.get(home));
			}
			if (random.nextInt(100) == 0) {
				int[] slots = random.ints(0, all.length).distinct().limit(all.length).filter(at -> all[at] != null).toArray();
				listed = SectionIds.of(slots, all);
				homes.listed();
				meant.clear();
				for (int j = 0; j < slots.length; j++) {
					meant.put(listed[j], all[slots[j]]);
				}
				assertEquals(slots.length, meant.size());
			}
		}
		assertTrue(homes.most() < 500, "up to " + homes.most());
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
		assertEquals(20, homes.radius(24), 1);
	}

	@Test
	void homesComeInTheOrderOfTheSlots() {
		var all = new Section[] {null, movedIn(1), null, movedIn(3)};
		assertArrayEquals(new int[] {1, 0}, SectionIds.of(new int[] {3, 1}, all));
		assertEquals(List.of(), List.of(new Integer[SectionIds.of(new int[0], all).length]));
	}
}
