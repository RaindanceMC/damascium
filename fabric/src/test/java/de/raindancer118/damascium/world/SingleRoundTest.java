package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.Test;

class SingleRoundTest {
	private static void run(Queue<Runnable> queue) {
		var round = new SingleRound();
		Runnable next;
		while ((next = round.next(queue)) != null) {
			next.run();
		}
	}

	@Test
	void doesNotAskAgainInTheSameTick() {
		var queue = new ConcurrentLinkedQueue<Runnable>();
		var order = new ArrayList<Integer>();
		queue.add(() -> order.add(1));
		queue.add(new Runnable() {
			private int tries;

			@Override
			public void run() {
				if (++tries < 3) {
					queue.add(this);
				} else {
					order.add(100);
				}
			}
		});
		queue.add(() -> order.add(2));
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> run(queue));
		assertEquals(List.of(1, 2), order);
		assertEquals(1, queue.size());
		queue.add(() -> order.add(3));
		run(queue);
		run(queue);
		assertEquals(List.of(1, 2, 3, 100), order);
		assertEquals(0, queue.size());
		run(queue);
	}
}
