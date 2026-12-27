package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.ground.Neighborhoods.Reach;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class NeighborhoodsTest {
	private static final Reach TREES = new Reach(1, 2);
	private static final Reach LIGHT = new Reach(-1, 0);

	/** Work that ends when the test says so, on the thread of the test. */
	private final ArrayDeque<Runnable> threads = new ArrayDeque<>();
	private final Neighborhoods neighborhoods = new Neighborhoods(threads::add);
	private final List<String> begun = new ArrayList<>();

	/** From 1.21.11 on even the place of a chunk needs it. */
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private CompletableFuture<String> begin(String name, int x, int z, Reach reach, int urgency) {
		var end = new CompletableFuture<String>();
		neighborhoods.run(new ChunkPos(x, z), reach, () -> urgency, () -> {
			begun.add(name);
			return end;
		});
		runAll();
		return end;
	}

	private void runAll() {
		while (!threads.isEmpty()) {
			threads.remove().run();
		}
	}

	private void end(CompletableFuture<String> work) {
		work.complete("");
		runAll();
	}

	@Test
	void whatIsFarApartGoesOnAtTheSameTime() {
		begin("a", 0, 0, TREES, 0);
		begin("b", 4, 0, TREES, 0);
		begin("c", 0, -4, TREES, 0);
		assertEquals(List.of("a", "b", "c"), begun);
	}

	/** Both could plant something in the chunk in between, or look at what the other one plants there. */
	@Test
	void whatIsCloseWaits() {
		var first = begin("a", 0, 0, TREES, 0);
		begin("b", 3, 3, TREES, 0);
		assertEquals(List.of("a"), begun);
		end(first);
		assertEquals(List.of("a", "b"), begun);
	}

	@Test
	void lightWaitsForTreesNextToIt() {
		var tree = begin("tree", 0, 0, TREES, 0);
		begin("next to it", 1, 1, LIGHT, 0);
		var further = begin("further", 2, 0, LIGHT, 0);
		assertEquals(List.of("tree", "further"), begun);
		begin("light", 3, 0, LIGHT, 0);
		assertEquals(List.of("tree", "further", "light"), begun);
		begin("another tree", 3, 1, TREES, 0);
		end(further);
		assertEquals(3, begun.size());
		end(tree);
		assertTrue(begun.contains("next to it"));
	}

	@Test
	void theMostUrgentGoesFirst() {
		var first = begin("a", 0, 0, TREES, 0);
		begin("far from the player", 1, 0, TREES, 33);
		begin("near", -1, 0, TREES, 31);
		end(first);
		assertEquals(List.of("a", "near"), begun);
	}

	@Test
	void failuresMakeRoomToo() {
		var result = neighborhoods.run(new ChunkPos(0, 0), TREES, () -> 0, () -> {
			throw new IllegalStateException("tree");
		});
		runAll();
		assertTrue(result.isCompletedExceptionally());
		assertEquals("tree", result.handle((value, failure) -> failure.getMessage()).join());
		begin("b", 0, 1, TREES, 0);
		assertEquals(List.of("b"), begun);
	}

	@Test
	void manyThreadsNeverMeet() throws InterruptedException {
		var random = new Random(4);
		var pool = Executors.newFixedThreadPool(8);
		var there = new Neighborhoods(pool);
		int side = 24;
		// By chunk, how many change it right now and how many look at it
		var changing = new AtomicInteger[side * side];
		var looking = new AtomicInteger[side * side];
		for (int i = 0; i < side * side; i++) {
			changing[i] = new AtomicInteger();
			looking[i] = new AtomicInteger();
		}
		var met = new AtomicInteger();
		var most = new AtomicInteger();
		var now = new AtomicInteger();
		var all = new ArrayList<CompletableFuture<Integer>>();
		for (int i = 0; i < 3000; i++) {
			int number = i;
			int x = 2 + random.nextInt(side - 4);
			int z = 2 + random.nextInt(side - 4);
			all.add(there.run(new ChunkPos(x, z), TREES, random::nextInt, () -> CompletableFuture.supplyAsync(() -> {
				most.accumulateAndGet(now.incrementAndGet(), Math::max);
				add(changing, side, x, z, 1, 1);
				add(looking, side, x, z, 2, 1);
				for (int j = 0; j < 25; j++) {
					int place = (z + j / 5 - 2) * side + x + j % 5 - 2;
					boolean isMine = Math.max(Math.abs(j / 5 - 2), Math.abs(j % 5 - 2)) < 2;
					if (changing[place].get() != (isMine ? 1 : 0) || isMine && looking[place].get() != 1) {
						met.incrementAndGet();
					}
				}
				add(looking, side, x, z, 2, -1);
				add(changing, side, x, z, 1, -1);
				now.decrementAndGet();
				return number;
			}, pool)));
		}
		for (int i = 0; i < all.size(); i++) {
			assertEquals(i, all.get(i).join());
		}
		assertEquals(0, met.get());
		assertTrue(most.get() > 1);
		pool.shutdown();
		assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
	}

	private static void add(AtomicInteger[] to, int side, int x, int z, int around, int number) {
		for (int i = -around; i <= around; i++) {
			for (int j = -around; j <= around; j++) {
				to[(z + i) * side + x + j].addAndGet(number);
			}
		}
	}

	@Test
	void theResultIsThatOfTheWork() {
		var ok = neighborhoods.run(new ChunkPos(0, 0), TREES, () -> 0, () -> CompletableFuture.completedFuture(5));
		var failed = neighborhoods.run(new ChunkPos(9, 0), TREES, () -> 0,
				() -> CompletableFuture.<Integer>failedFuture(new IllegalStateException("late")));
		runAll();
		assertEquals(5, ok.join());
		assertFalse(ok.isCompletedExceptionally());
		assertEquals("late", failed.handle((value, failure) -> failure instanceof CompletionException ? "" : failure.getMessage()).join());
	}
}
