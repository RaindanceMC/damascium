package de.raindancer118.damascium.models;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Where in an array each variable is. The models of one entity share what it remembers, so all of them ask here. */
final class Slots {
	private final Map<String, Integer> known = new HashMap<>();
	/** The values before anybody gave the variables one, longer than there are variables. */
	double[] first = new double[64];

	/** Adds a variable that is not there yet. */
	int add(String name, double firstValue) {
		return known.computeIfAbsent(name, any -> {
			int slot = known.size();
			if (slot == first.length) {
				first = Arrays.copyOf(first, 2 * slot);
			}
			first[slot] = firstValue;
			return slot;
		});
	}

	/** @return null for something that nobody reads in a later frame */
	Integer get(String name) {
		return known.get(name);
	}

	int count() {
		return known.size();
	}
}
