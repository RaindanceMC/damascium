package de.raindancer118.damascium;

/** Render distances, up to four times as far as Minecraft goes. */
public final class Distance {
	public static final int MOST = 128;
	/** Minecraft's own renderer has several heavy objects per section, for more than this no memory is enough. */
	public static final int MINECRAFTS_MOST = 32;
	private static final int LEAST = 2;
	private static final int FINE = 64;
	/** The last place on the slider. */
	public static final int LAST = placeOf(MOST);

	private Distance() {
	}

	/** Beyond Minecraft's distances a single chunk makes no difference: steps of four up to 64, then of eight. */
	public static int at(int place) {
		int far = place - (MINECRAFTS_MOST - LEAST);
		int steps = (FINE - MINECRAFTS_MOST) / 4;
		return far <= 0 ? place + LEAST : far <= steps ? MINECRAFTS_MOST + 4 * far : FINE + 8 * (far - steps);
	}

	public static int placeOf(int distance) {
		int near = Math.min(distance, MINECRAFTS_MOST) - LEAST;
		int middle = (Math.clamp(distance, MINECRAFTS_MOST, FINE) - MINECRAFTS_MOST) / 4;
		return near + middle + (Math.max(distance, FINE) - FINE) / 8;
	}

	/** The packet to the server has one signed byte for it. */
	public static int toSend(int distance) {
		return Math.min(distance, Byte.MAX_VALUE);
	}

	/** @return what the player meant with it */
	public static int received(int sent) {
		return sent == Byte.MAX_VALUE ? MOST : sent;
	}
}
