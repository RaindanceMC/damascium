package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Arrays;
import java.util.BitSet;

/**
 * Small numbers for the sections that have something to draw. Most of a world is air or solid stone, so tables by these numbers take
 * a fraction of what tables with a place for every section would. See docs/PROOF.md, lemma 32.
 */
final class SectionIds {
	private Section[] residents = new Section[256];
	private final IntArrayList free = new IntArrayList();
	/** Still named by the list that is drawn right now. */
	private final IntArrayList left = new IntArrayList();
	private int most;

	void moveIn(Section section) {
		int home = free.isEmpty() ? most++ : free.popInt();
		if (home == residents.length) {
			residents = Arrays.copyOf(residents, 2 * home);
		}
		residents[home] = section;
		section.home = home;
	}

	void moveOut(Section section) {
		residents[section.home] = null;
		left.add(section.home);
		section.home = -1;
	}

	/** There is a new list, without those that moved out. */
	void listed() {
		free.addAll(left);
		left.clear();
	}

	/** @return null if nobody lives there any more */
	Section at(int home) {
		return residents[home];
	}

	/** @return one more than the largest number so far */
	int most() {
		return most;
	}

	/** @return up to how many chunks away everything would fit into as many columns as have somebody living in them now */
	int radius(int height) {
		var columns = new BitSet();
		for (int home = 0; home < most; home++) {
			if (residents[home] != null) {
				columns.set(residents[home].slot / height);
			}
		}
		return (int) Math.sqrt(columns.cardinality() / Math.PI);
	}

	/**
	 * @param all by slot.
	 * @return the homes of the sections in these slots, in the same order
	 */
	static int[] of(int[] slots, Section[] all) {
		int[] homes = new int[slots.length];
		for (int i = 0; i < homes.length; i++) {
			homes[i] = all[slots[i]].home;
		}
		return homes;
	}
}
