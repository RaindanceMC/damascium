package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;

class CourierTest {
	private record Alarm(long time, Runnable task) {}

	private final PriorityQueue<Alarm> alarms = new PriorityQueue<>((a, b) -> Long.compare(a.time, b.time));
	private final List<Integer> sent = new ArrayList<>();
	private long now = 5;
	private long limit = 1000;
	private final Courier courier = new Courier(() -> limit, () -> now, (nanos, task) -> alarms.add(new Alarm(now + nanos, task)));

	private void offer(int number, int bytes) {
		courier.offer(done -> {
			sent.add(number);
			done.accept(bytes);
		});
	}

	private void pass(long millis) {
		long end = now + TimeUnit.MILLISECONDS.toNanos(millis);
		while (!alarms.isEmpty() && alarms.peek().time <= end) {
			var alarm = alarms.remove();
			now = Math.max(now, alarm.time);
			alarm.task.run();
		}
		now = end;
	}

	@Test
	void keepsToTheLimit() {
		for (int i = 0; i < 100; i++) {
			offer(i, 100);
		}
		// One second may come at once
		assertEquals(10, sent.size());
		pass(3000);
		assertEquals(40, sent.size(), 1);
		pass(6100);
		assertEquals(100, sent.size());
		for (int i = 0; i < 100; i++) {
			assertEquals(i, sent.get(i));
		}
		assertTrue(alarms.isEmpty(), "Nothing may go on ticking once all is sent");
	}

	/** Or it would never arrive. */
	@Test
	void whatIsLargerThanTheLimitStillGoes() {
		offer(0, 5000);
		offer(1, 10);
		assertEquals(List.of(0), sent);
		pass(3900);
		assertEquals(1, sent.size());
		pass(200);
		assertEquals(2, sent.size());
	}

	@Test
	void withoutALimitNobodyWaits() {
		limit = 0;
		for (int i = 0; i < 100; i++) {
			offer(i, 1 << 20);
		}
		assertEquals(100, sent.size());
		assertTrue(alarms.isEmpty());
	}

	@Test
	void doesNotSendAheadOfTheConnection() {
		var open = new ArrayList<IntConsumer>();
		limit = 0;
		for (int i = 0; i < 20; i++) {
			courier.offer(open::add);
		}
		assertEquals(Courier.AT_ONCE, open.size());
		open.getFirst().accept(1);
		assertEquals(Courier.AT_ONCE + 1, open.size());
		open.getFirst().accept(1);
		assertEquals(Courier.AT_ONCE + 1, open.size(), "The same one does not count twice");
	}

	@Test
	void whoeverAsksTooMuchIsNotHeard() {
		for (int i = 0; i < Courier.MOST_WAITING + Courier.AT_ONCE; i++) {
			assertTrue(courier.offer(done -> {}));
		}
		assertFalse(courier.offer(done -> {}));
		courier.clear();
		assertTrue(courier.offer(done -> {}));
	}
}
