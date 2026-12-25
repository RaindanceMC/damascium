package de.raindancer118.damascium.shading;

/** Follows a value and gets half way to it in a certain time. */
final class SmoothedValue {
	private float value;
	private boolean hasStarted;

	/**
	 * @param up tenths of a second until half of the way up is done, 0 to be there at once, and down likewise
	 * @param seconds since the last call
	 */
	float follow(float target, float up, float down, float seconds) {
		float half = target > value ? up : down;
		if (!hasStarted || half == 0) {
			hasStarted = true;
			value = target;
		} else {
			float part = 1 - (float) Math.exp(-Math.log(2) / (half * 0.1F) * seconds);
			value = (1 - part) * value + part * target;
		}
		return value;
	}

	void continueFrom(SmoothedValue before) {
		value = before.value;
		hasStarted = before.hasStarted;
	}
}
