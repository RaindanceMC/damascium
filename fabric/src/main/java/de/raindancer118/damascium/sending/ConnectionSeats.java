package de.raindancer118.damascium.sending;

import java.lang.ref.WeakReference;

/**
 * Gives each of the first connections a number below {@link #COUNT}, so that a set of connections fits into a few bits. A closed connection
 * loses its seat when a new one needs it. Theorem 5 of docs/proof/sending.md.
 */
public final class ConnectionSeats {
	/** Implemented by {@code ServerGamePacketListenerImpl}. */
	public interface Seated {
		int damascium$seat();

		void damascium$setSeat(int seat);

		/** @return whether the connection is closed, so that somebody else may have the seat */
		boolean damascium$isGone();
	}

	public static final int COUNT = 128;
	/** The connection has not asked for a seat yet. */
	public static final int UNASSIGNED = -1;
	/** There was no seat left, or somebody else has got it by now. */
	public static final int NONE = -2;

	@SuppressWarnings("unchecked")
	private static final WeakReference<Seated>[] HOLDERS = new WeakReference[COUNT];
	/** Goes up whenever a seat changes hands. As long as it stays the same, the bit of a seat always means the same connection. */
	static volatile int changes;

	private ConnectionSeats() {}

	/** @return {@link #NONE} or the seat of the connection, which gets one if it has not asked before */
	static int of(Object connection) {
		if (!(connection instanceof Seated guest)) {
			return NONE;
		}
		int seat = guest.damascium$seat();
		return seat == UNASSIGNED ? assign(guest) : seat;
	}

	private static synchronized int assign(Seated guest) {
		int seat = findUnused();
		if (seat == NONE) {
			seat = takeFromClosed();
		}
		if (seat != NONE) {
			HOLDERS[seat] = new WeakReference<>(guest);
		}
		guest.damascium$setSeat(seat);
		return seat;
	}

	private static int findUnused() {
		for (int i = 0; i < COUNT; i++) {
			if (HOLDERS[i] == null) {
				return i;
			}
		}
		return NONE;
	}

	private static int takeFromClosed() {
		for (int i = 0; i < COUNT; i++) {
			var before = HOLDERS[i].get();
			if (before == null || before.damascium$isGone()) {
				if (before != null) {
					before.damascium$setSeat(NONE);
				}
				changes++;
				return i;
			}
		}
		return NONE;
	}
}
