package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;
import java.util.BitSet;

/**
 * Small numbers for the sections that have something to draw. Most of a world is air or solid stone, so tables by these numbers take a
 * fraction of what tables with a place for every section would. See docs/PROOF.md, lemma 32.
 */
final class SectionIds {
	private Section[] sections = new Section[256];
	private final IntArrayList free = new IntArrayList();
	/** Given back, but still named by the list that is drawn right now. */
	private final IntArrayList released = new IntArrayList();
	private int limit;

	void assign(Section section) {
		int id = free.isEmpty() ? limit++ : free.popInt();
		if (id == sections.length) {
			sections = Arrays.copyOf(sections, 2 * id);
		}
		sections[id] = section;
		section.id = id;
	}

	void release(Section section) {
		sections[section.id] = null;
		released.add(section.id);
		section.id = -1;
	}

	/** There is a new list, which does not name any released section. */
	void reuseReleased() {
		free.addAll(released);
		released.clear();
	}

	/** @return null if the section was released */
	Section get(int id) {
		return sections[id];
	}

	/** @return one more than the largest number so far */
	int limit() {
		return limit;
	}

	/** @return up to how many chunks away everything would fit into as many columns as have something to draw now */
	int radius(int height) {
		var columns = new BitSet();
		for (int id = 0; id < limit; id++) {
			if (sections[id] != null) {
				columns.set(sections[id].slot / height);
			}
		}
		return (int) Math.sqrt(columns.cardinality() / Math.PI);
	}

	/**
	 * @param all by slot
	 * @return the ids of the sections in these slots, in the same order
	 */
	static int[] of(int[] slots, Section[] all) {
		int[] ids = new int[slots.length];
		for (int i = 0; i < ids.length; i++) {
			ids[i] = all[slots[i]].id;
		}
		return ids;
	}
}
