package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WorkersTest {
	@BeforeAll
	static void start() {
		Workers.mesher = () -> null;
	}

	@Test
	void spareJobsLeaveMostThreadsFreeAndNoneIsLost() throws InterruptedException {
		int jobs = 500;
		var open = new CountDownLatch(jobs);
		var atOnce = new AtomicInteger();
		var most = new AtomicInteger();
		for (int i = 0; i < jobs; i++) {
			int number = i;
			Workers.submitSpare(mesher -> {
				most.accumulateAndGet(atOnce.incrementAndGet(), Math::max);
				Thread.yield();
				atOnce.decrementAndGet();
				open.countDown();
				if (number % 50 == 0) {
					throw new IllegalStateException("Meant to fail, its thread has to go on");
				}
			});
			if (number % 100 == 99) {
				// Long enough for the queue to run dry in between
				Thread.sleep(20);
			}
		}
		assertTrue(open.await(10, TimeUnit.SECONDS), "left " + open.getCount());
		assertEquals(1, most.get());
	}

	@Test
	void urgentJobsDoNotWaitForAllSpareOnes() throws InterruptedException {
		int spare = 200;
		var done = new AtomicInteger();
		var before = new AtomicInteger();
		var last = new CountDownLatch(spare);
		var urgent = new CountDownLatch(1);
		for (int i = 0; i < spare; i++) {
			Workers.submitSpare(mesher -> {
				try {
					Thread.sleep(2);
				} catch (InterruptedException stop) {
					Thread.currentThread().interrupt();
				}
				done.incrementAndGet();
				last.countDown();
			});
		}
		Workers.submit(mesher -> {
			before.set(done.get());
			urgent.countDown();
		});
		assertTrue(urgent.await(10, TimeUnit.SECONDS));
		assertTrue(before.get() < spare / 2, "after " + before);
		assertTrue(last.await(10, TimeUnit.SECONDS));
		assertEquals(spare, done.get());
	}
}
