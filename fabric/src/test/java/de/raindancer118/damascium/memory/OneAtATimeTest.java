package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.ReportedException;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ThreadingDetector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class OneAtATimeTest {
	private static final class List implements OneAtATime.Guarded {
		private final AtomicInteger state = new AtomicInteger();
		private ThreadingDetector detector;

		@Override
		public int damascium$state() {
			return state.get();
		}

		@Override
		public boolean damascium$compareAndSetState(int expected, int next) {
			return state.compareAndSet(expected, next);
		}

		@Override
		public ThreadingDetector damascium$detector() {
			return detector;
		}

		@Override
		public void damascium$setDetector(ThreadingDetector detector) {
			this.detector = detector;
		}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void oneAfterTheOtherNeedsNoDetector() {
		var list = new List();
		for (int i = 0; i < 10; i++) {
			OneAtATime.acquire(list);
			OneAtATime.release(list);
		}
		assertNull(list.detector);
		assertEquals(OneAtATime.FREE, list.state.get());
	}

	/** Both get the crash with the stacks of both, as in Minecraft. */
	@Test
	void bothWhoCollideCrash() {
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			var list = new List();
			OneAtATime.acquire(list);
			var other = CompletableFuture.runAsync(() -> OneAtATime.acquire(list),
					task -> Thread.ofPlatform().name("the other one").start(task));
			while (list.detector == null || !waits("the other one")) {
				Thread.onSpinWait();
			}
			var mine = assertThrows(ReportedException.class, () -> OneAtATime.release(list));
			var theirs = assertThrows(CompletionException.class, other::join);
			assertEquals(mine, theirs.getCause());
			assertNotNull(mine.getReport().getDetails());
			assertEquals(true, mine.getReport().getDetails().contains("the other one"));
		});
	}

	private static boolean waits(String name) {
		return Thread.getAllStackTraces().keySet().stream()
				.anyMatch(thread -> thread.getName().equals(name) && thread.getState() == Thread.State.WAITING);
	}

	/** Never both inside at once without a crash, whatever the timing. */
	@Test
	void nobodyGetsInUnnoticed() {
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			for (int round = 0; round < 3000; round++) {
				var list = new List();
				var inside = new AtomicInteger();
				var together = new AtomicInteger();
				var barrier = new CyclicBarrier(2);
				Runnable use = () -> {
					try {
						barrier.await();
						OneAtATime.acquire(list);
						if (inside.incrementAndGet() > 1) {
							together.incrementAndGet();
						}
						inside.decrementAndGet();
						OneAtATime.release(list);
					} catch (ReportedException noticed) {
						// Fine
					} catch (Exception broken) {
						throw new IllegalStateException(broken);
					}
				};
				var other = Thread.startVirtualThread(use);
				use.run();
				other.join();
				assertEquals(0, together.get());
			}
		});
	}
}
