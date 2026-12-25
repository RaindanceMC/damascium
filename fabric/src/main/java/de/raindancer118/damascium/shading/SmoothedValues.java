package de.raindancer118.damascium.shading;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** All smoothed values of a pack, in the order in which it asks for them. */
final class SmoothedValues {
	/** How long the last picture took. */
	final Supplier<Float> seconds;
	private final List<SmoothedValue> values = new ArrayList<>();

	SmoothedValues(Supplier<Float> seconds) {
		this.seconds = seconds;
	}

	SmoothedValue add() {
		var value = new SmoothedValue();
		values.add(value);
		return value;
	}

	/** @param before of the same pack with other options. If those changed how many values there are, it is not clear which is which */
	void continueFrom(SmoothedValues before) {
		if (values.size() == before.values.size()) {
			for (int i = 0; i < values.size(); i++) {
				values.get(i).continueFrom(before.values.get(i));
			}
		}
	}
}
