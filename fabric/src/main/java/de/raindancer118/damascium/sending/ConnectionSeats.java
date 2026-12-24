package de.raindancer118.damascium.sending;

import java.lang.ref.WeakReference;

/** Gives the first connections a number below {@link #COUNT} each, so that a set of them fits into a few bits. */
public final class ConnectionSeats {
	public static final int COUNT = 128;
	/** Has not asked for a seat yet */
	public static final int NEW = -1;
	/** Never gets one (again) */
	public static final int NONE = -2;

	public interface Seated {
		int damascium$seat();

		void damascium$sit(int seat);

		/** Whether somebody else may have the seat */
		boolean damascium$isGone();
	}

	@SuppressWarnings("unchecked")
	private static final WeakReference<Seated>[] TAKEN = new WeakReference[COUNT];
	/** Goes up whenever a seat changes hands: until then the bit of a seat means the same connection everywhere */
	static volatile int changes;

	private ConnectionSeats() {
	}

	static int of(Object connection) {
		if (!(connection instanceof Seated guest)) {
			return NONE;
		}
		int seat = guest.damascium$seat();
		return seat == NEW ? take(guest) : seat;
	}

	private static synchronized int take(Seated guest) {
		int seat = NONE;
		for (int i = 0; i < COUNT && seat < 0; i++) {
			if (TAKEN[i] == null) {
				seat = i;
			}
		}
		for (int i = 0; i < COUNT && seat < 0; i++) {
			var before = TAKEN[i].get();
			if (before == null || before.damascium$isGone()) {
				if (before != null) {
					before.damascium$sit(NONE);
				}
				seat = i;
				changes++;
			}
		}
		if (seat >= 0) {
			TAKEN[seat] = new WeakReference<>(guest);
		}
		guest.damascium$sit(seat);
		return seat;
	}
}
