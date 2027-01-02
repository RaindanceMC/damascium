package de.raindancer118.damascium.horizon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

/** Brings one player their tiles, in the order in which they have asked and not faster than allowed. For several threads. */
final class Courier {
	interface Delivery {
		/** @param done wants to know how many bytes it was, once it is on its way */
		void start(IntConsumer done);
	}

	interface Alarm {
		void ring(long nanos, Runnable task);
	}

	/** So many are under way together. */
	static final int AT_ONCE = 4;
	/** Our own players never ask for so many at once. */
	static final int MOST_WAITING = 4 * TileMessage.Question.MOST;
	private static final double SECOND = TimeUnit.SECONDS.toNanos(1);

	private final LongSupplier limit;
	private final LongSupplier clock;
	private final Alarm alarm;
	private final ArrayDeque<Delivery> waiting = new ArrayDeque<>();
	private int underway;
	/** Bytes that may go right now. Below 0 after a large tile. */
	private double allowance = Double.POSITIVE_INFINITY;
	private long lastTime;
	private boolean isAlarmSet;

	/**
	 * @param limit bytes per second, or 0 for as fast as possible
	 * @param clock in nanoseconds
	 */
	Courier(LongSupplier limit, LongSupplier clock, Alarm alarm) {
		this.limit = limit;
		this.clock = clock;
		this.alarm = alarm;
		lastTime = clock.getAsLong();
	}

	/** @return false if too many are waiting already */
	boolean offer(Delivery delivery) {
		synchronized (this) {
			if (waiting.size() >= MOST_WAITING) {
				return false;
			}
			waiting.add(delivery);
		}
		goOn();
		return true;
	}

	/** Nobody waits any more. */
	synchronized void clear() {
		waiting.clear();
	}

	private void goOn() {
		var next = new ArrayList<Delivery>(AT_ONCE);
		synchronized (this) {
			long most = limit.getAsLong();
			refill(most);
			while (underway < AT_ONCE && !waiting.isEmpty() && (most <= 0 || allowance > 0)) {
				next.add(waiting.remove());
				underway++;
				if (most > 0) {
					// How large the next one is, only shows once this one is done
					break;
				}
			}
			if (next.isEmpty() && most > 0 && allowance <= 0 && !waiting.isEmpty() && !isAlarmSet) {
				isAlarmSet = true;
				alarm.ring((long) Math.ceil((1 - allowance) / most * SECOND), () -> {
					synchronized (this) {
						isAlarmSet = false;
					}
					goOn();
				});
			}
		}
		next.forEach(this::start);
	}

	private void refill(long most) {
		long now = clock.getAsLong();
		allowance = most <= 0 ? Double.POSITIVE_INFINITY : Math.min(most, allowance + (now - lastTime) / SECOND * most);
		lastTime = now;
	}

	private void start(Delivery delivery) {
		var isDone = new AtomicBoolean();
		IntConsumer done = bytes -> {
			if (isDone.compareAndSet(false, true)) {
				synchronized (this) {
					underway--;
					allowance -= bytes;
				}
				goOn();
			}
		};
		try {
			delivery.start(done);
		} catch (RuntimeException failure) {
			done.accept(0);
			throw failure;
		}
	}
}
