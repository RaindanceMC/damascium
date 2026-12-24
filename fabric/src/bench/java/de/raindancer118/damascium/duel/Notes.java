package de.raindancer118.damascium.duel;

/** What was wrong at the first few places, so nobody has to read about the same mistake a thousand times. */
public final class Notes {
	private static final int MOST = 12;

	private final StringBuilder text = new StringBuilder();
	private int count;

	public boolean hasRoom() {
		return count < MOST;
	}

	public void add(String format, Object... values) {
		count++;
		text.append(String.format(format, values));
	}

	/** Starts over. */
	public String take() {
		var all = text.toString();
		text.setLength(0);
		count = 0;
		return all;
	}
}
