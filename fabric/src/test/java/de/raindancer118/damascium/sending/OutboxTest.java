package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class OutboxTest {
	/** Collects what a loop is given instead of running it. */
	private static final class Loop implements Executor {
		final List<Runnable> given = new ArrayList<>();

		@Override
		public void execute(Runnable task) {
			given.add(task);
		}

		void run() {
			given.forEach(Runnable::run);
			given.clear();
		}
	}

	@Test
	void keepsTheOrder() {
		var random = new Random(118);
		for (int round = 0; round < 500; round++) {
			var outbox = new Outbox();
			var loop = new Loop();
			var ran = new ArrayList<Integer>();
			int tasks = random.nextInt(300);
			for (int i = 0; i < tasks; i++) {
				int number = i;
				boolean now = random.nextInt(10) == 0;
				outbox.add(loop, () -> ran.add(number), now);
				if (random.nextInt(20) == 0) {
					outbox.submit(loop);
					now = true;
				}
				if (now) {
					loop.run();
					assertEquals(i + 1, ran.size(), "whoever may not wait takes the others along");
				}
			}
			outbox.submit(loop);
			loop.run();
			assertEquals(IntStream.range(0, tasks).boxed().toList(), ran);
		}
	}

	@Test
	void wakesTheLoopOnce() {
		var outbox = new Outbox();
		var loop = new Loop();
		for (int i = 0; i < 50; i++) {
			outbox.add(loop, () -> { }, false);
		}
		assertEquals(0, loop.given.size());
		outbox.submit(loop);
		assertEquals(1, loop.given.size());
		outbox.submit(loop);
		assertEquals(1, loop.given.size(), "nothing to hand over");
	}

	@Test
	void neverHoldsMany() {
		var outbox = new Outbox();
		var loop = new Loop();
		for (int i = 0; i < 64; i++) {
			outbox.add(loop, () -> { }, false);
		}
		assertEquals(1, loop.given.size());
	}

	@Test
	void oneThatThrowsDoesNotStopTheOthers() {
		var outbox = new Outbox();
		var loop = new Loop();
		var ran = new ArrayList<Integer>();
		outbox.add(loop, () -> ran.add(1), false);
		outbox.add(loop, () -> {
			throw new IllegalStateException("meant to happen");
		}, false);
		outbox.add(loop, () -> ran.add(2), false);
		outbox.submit(loop);
		loop.run();
		assertEquals(List.of(1, 2), ran);
	}

	/** Every thread's own tasks stay in order, none gets lost and none runs twice. */
	@Test
	void manyThreads() throws InterruptedException {
		var outbox = new Outbox();
		var loop = Executors.newSingleThreadExecutor();
		var ran = new ArrayList<int[]>();
		var threads = IntStream.range(0, 4).mapToObj(thread -> new Thread(() -> {
			var random = new Random(thread);
			for (int i = 0; i < 20_000; i++) {
				int number = i;
				outbox.add(loop, () -> ran.add(new int[] {thread, number}), thread > 0 || random.nextInt(30) == 0);
			}
		})).toList();
		threads.forEach(Thread::start);
		for (var thread : threads) {
			thread.join();
		}
		outbox.submit(loop);
		loop.shutdown();
		assertTrue(loop.awaitTermination(20, TimeUnit.SECONDS));
		assertEquals(80_000, ran.size());
		int[] next = new int[4];
		for (var task : ran) {
			assertEquals(next[task[0]]++, task[1]);
		}
	}
}
