package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class WorkersTest {
	/** Without a game there is no real one. */
	private static final Queue<WeakReference<Mesher>> MADE = new ConcurrentLinkedQueue<>();

	@BeforeAll
	static void start() throws ReflectiveOperationException {
		var field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		var unsafe = (Unsafe) field.get(null);
		Workers.patience = 50;
		Workers.mesher = () -> {
			try {
				var mesher = (Mesher) unsafe.allocateInstance(Mesher.class);
				MADE.add(new WeakReference<>(mesher));
				return mesher;
			} catch (InstantiationException impossible) {
				throw new AssertionError(impossible);
			}
		};
	}

	@Test
	void allPartsAreDoneBeforeItReturns() {
		for (int parts : new int[] {1, 2, 7, 500}) {
			var done = new AtomicIntegerArray(parts);
			Workers.runNow(parts, Workers.mesher.get(), (mesher, i) -> done.incrementAndGet(i));
			for (int i = 0; i < parts; i++) {
				assertEquals(1, done.get(i));
			}
		}
	}

	@Test
	void whoHasNothingToDoKeepsNothing() throws InterruptedException {
		for (int round = 0; round < 3; round++) {
			int jobs = 100;
			var done = new CountDownLatch(jobs);
			var without = new AtomicInteger();
			for (int i = 0; i < jobs; i++) {
				Workers.submit(mesher -> {
					if (mesher == null) {
						without.incrementAndGet();
					}
					done.countDown();
				});
			}
			assertTrue(done.await(10, TimeUnit.SECONDS));
			assertEquals(0, without.get());
			assertFalse(MADE.isEmpty());
			for (int i = 0; i < 100 && !MADE.isEmpty(); i++) {
				Thread.sleep(50);
				System.gc();
				MADE.removeIf(one -> one.refersTo(null));
			}
			assertTrue(MADE.isEmpty(), MADE.size() + " left");
		}
	}

	@Test
	void spareJobsUseNoMoreThreadsThanAllowedAndNoneIsLost() throws InterruptedException {
		for (int allowed : new int[] {1, 3, 1}) {
			Workers.allowSpare(allowed);
			int jobs = 500;
			var open = new CountDownLatch(jobs);
			var atOnce = new AtomicInteger();
			var most = new AtomicInteger();
			for (int i = 0; i < jobs; i++) {
				int number = i;
				Workers.submitSpare(mesher -> {
					most.accumulateAndGet(atOnce.incrementAndGet(), Math::max);
					LockSupport.parkNanos(20_000);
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
			assertTrue(most.get() <= allowed && (allowed == 1 || most.get() > 1), most + " of " + allowed);
		}
	}

	@Test
	void noSpareJobIsLostWhileTheLimitChanges() throws InterruptedException {
		int jobs = 20_000;
		var open = new CountDownLatch(jobs);
		for (int i = 0; i < jobs; i++) {
			Workers.allowSpare(1 + i / 7 % 4);
			Workers.submitSpare(mesher -> open.countDown());
		}
		Workers.allowSpare(1);
		assertTrue(open.await(10, TimeUnit.SECONDS), "left " + open.getCount());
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
