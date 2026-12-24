package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BackgroundWorkTest {
	@Test
	void everythingGetsDoneOnceWheneverSomebodyHurries() {
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			for (int round = 0; round < 300; round++) {
				var many = new AtomicInteger();
				var done = new AtomicInteger();
				var later = new BackgroundWork("test", Duration.ZERO, task -> {
					many.incrementAndGet();
					Thread.startVirtualThread(task);
				});
				var results = IntStream.range(0, 50).mapToObj(i -> CompletableFuture.runAsync(done::incrementAndGet, later)).toList();
				if (round % 2 > 0) {
					Thread.sleep(0, round * 1000);
					later.hurry();
				}
				results.forEach(CompletableFuture::join);
				assertEquals(50, done.get());
				assertTrue(round % 2 > 0 || many.get() == 0);
			}
		});
	}

	@Test
	void whatIsLeftGoesToTheOthersAtOnce() {
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			var gate = new CountDownLatch(1);
			var begun = new CountDownLatch(1);
			var later = new BackgroundWork("test", Duration.ZERO, Thread::startVirtualThread);
			var slow = CompletableFuture.runAsync(() -> {
				begun.countDown();
				await(gate);
			}, later);
			var waiting = CompletableFuture.supplyAsync(() -> 7, later);
			begun.await();
			later.hurry();
			assertEquals(7, waiting.join());
			gate.countDown();
			slow.join();
		});
	}

	private static void await(CountDownLatch gate) {
		try {
			gate.await();
		} catch (InterruptedException stop) {
			throw new IllegalStateException(stop);
		}
	}
}
