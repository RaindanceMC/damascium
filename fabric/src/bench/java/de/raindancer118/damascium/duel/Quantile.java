package de.raindancer118.damascium.duel;

import java.util.Collection;
import java.util.List;

/** The value that a share of all values stays below: .5 for the usual one, .99 for the worst in a hundred, 1 for the worst. */
final class Quantile {
	private Quantile() {}

	static double of(Collection<Double> values, double share) {
		return ofSorted(values.stream().sorted().toList(), share);
	}

	static double ofSorted(List<Double> sorted, double share) {
		return sorted.isEmpty() ? 0 : sorted.get(Math.min(sorted.size() - 1, (int) (sorted.size() * share)));
	}
}
