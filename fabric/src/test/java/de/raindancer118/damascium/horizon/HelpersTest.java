package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class HelpersTest {
	private final Helpers helpers = new Helpers(3);

	@AfterEach
	void close() {
		helpers.close();
	}

	private static List<Integer> numbers(int count) {
		return IntStream.range(0, count).boxed().toList();
	}

	@Test
	void resultsKeepTheirOrder() {
		for (int count : new int[] {0, 1, 2, 500}) {
			assertEquals(numbers(count).stream().map(i -> i % 7 == 0 ? null : 3 * i).toList(),
					helpers.each(numbers(count), i -> i % 7 == 0 ? null : 3 * i));
		}
	}

	@Test
	void everybodyTakesPart() {
		var all = new CountDownLatch(4);
		var threads = ConcurrentHashMap.newKeySet();
		helpers.each(numbers(4), i -> {
			threads.add(Thread.currentThread());
			all.countDown();
			try {
				return all.await(10, TimeUnit.SECONDS);
			} catch (InterruptedException stop) {
				throw new IllegalStateException(stop);
			}
		});
		assertEquals(4, threads.size());
		assertTrue(threads.contains(Thread.currentThread()));
	}

	/** Otherwise whoever waits for a tile would wait for everything that is read meanwhile. */
	@Test
	void doesNotNeedAnybodyWhoIsBusy() {
		var end = new CountDownLatch(1);
		for (int i = 0; i < 9; i++) {
			helpers.execute(() -> {
				try {
					end.await();
				} catch (InterruptedException stop) {
					Thread.currentThread().interrupt();
				}
			});
		}
		assertEquals(numbers(50), helpers.each(numbers(50), i -> i));
		end.countDown();
	}

	@Test
	void whatGoesWrongDoesNotStopTheOthers() {
		var done = new AtomicInteger();
		var failure = assertThrows(IllegalStateException.class, () -> helpers.each(numbers(50), i -> {
			if (i == 5) {
				throw new IllegalStateException("five");
			}
			return done.incrementAndGet();
		}));
		assertEquals("five", failure.getMessage());
		assertEquals(49, done.get());
	}
}
