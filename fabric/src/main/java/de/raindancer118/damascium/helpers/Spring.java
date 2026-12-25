package de.raindancer118.damascium.helpers;

/** Follows a value like something heavy on a soft spring that never swings over. */
final class Spring {
	/** Nobody sees less than this. */
	private static final double CLOSE = 1e-5;

	double at;
	/** Per second. */
	double speed;

	/** @param pace how fast it follows: after a second divided by it, a quarter of the way is done */
	void step(double to, double pace, double seconds) {
		double off = at - to;
		double push = speed + pace * off;
		double fade = Math.exp(-pace * seconds);
		at = to + (off + push * seconds) * fade;
		speed = (speed - pace * push * seconds) * fade;
	}

	/** Hits it so that it gets as far as this before it comes back, if it is at rest. */
	void push(double far, double pace) {
		speed += far * pace * Math.E;
	}

	boolean rests() {
		return Math.abs(at) < CLOSE && Math.abs(speed) < CLOSE;
	}

	void stop() {
		at = 0;
		speed = 0;
	}
}
