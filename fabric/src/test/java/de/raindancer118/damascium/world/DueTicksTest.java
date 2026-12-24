package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;
import org.junit.jupiter.api.Test;

class DueTicksTest {
	private record Place(String type, BlockPos pos) {}

	/** Minecraft's rules, written down again: a list for what comes, and a set of places that forgets one with every tick. */
	private static final class Model {
		private final List<SavedTick<String>> pending;
		private final List<ScheduledTick<String>> queue = new ArrayList<>();
		private final Set<Place> places = new HashSet<>();
		private boolean isPending = true;

		Model(List<SavedTick<String>> pending) {
			this.pending = pending;
			pending.forEach(tick -> places.add(new Place(tick.type(), tick.pos())));
		}

		void unpack(long now) {
			for (int i = 0; isPending && i < pending.size(); i++) {
				queue.add(pending.get(i).unpack(now, i - pending.size()));
			}
			isPending = false;
		}

		void schedule(ScheduledTick<String> tick) {
			if (places.add(new Place(tick.type(), tick.pos()))) {
				queue.add(tick);
			}
		}

		ScheduledTick<String> poll() {
			var next = queue.stream().min(ScheduledTick.DRAIN_ORDER).orElse(null);
			if (next != null) {
				queue.remove(next);
				places.remove(new Place(next.type(), next.pos()));
			}
			return next;
		}

		int count() {
			return queue.size() + (isPending ? pending.size() : 0);
		}
	}

	private static BlockPos place(Random random) {
		return new BlockPos(random.nextInt(3), random.nextInt(4), random.nextInt(3));
	}

	private static String type(Random random) {
		return random.nextBoolean() ? "water" : "lava";
	}

	@Test
	void answersLikeMinecraft() {
		var random = new Random(34);
		int found = 0;
		for (int round = 0; round < 5_000; round++) {
			var pending = new ArrayList<SavedTick<String>>();
			for (int i = random.nextInt(20); i > 0; i--) {
				// The same place twice happens in files
				pending.add(new SavedTick<>(type(random), place(random), random.nextInt(5), TickPriority.NORMAL));
			}
			var expected = new Model(pending);
			var actual = new LevelChunkTicks<>(pending);
			for (int step = 0; step < 30; step++) {
				switch (random.nextInt(9)) {
					case 0 -> {
						expected.unpack(step);
						actual.unpack(step);
					}
					case 1, 2 -> {
						var tick = new ScheduledTick<>(type(random), place(random), step + random.nextInt(4), 1_000 * round + step);
						expected.schedule(tick);
						actual.schedule(tick);
					}
					case 3, 4 -> assertEquals(expected.poll(), actual.poll());
					case 5 -> {
						int height = random.nextInt(4);
						for (var tick : List.copyOf(expected.queue)) {
							if (tick.pos().getY() == height) {
								expected.queue.remove(tick);
								expected.places.remove(new Place(tick.type(), tick.pos()));
							}
						}
						actual.removeIf(tick -> tick.pos().getY() == height);
					}
					default -> {
						var place = new Place(type(random), place(random));
						boolean is = actual.hasScheduledTick(place.pos, place.type);
						assertEquals(expected.places.contains(place), is);
						found += is ? 1 : 0;
					}
				}
				assertEquals(expected.count(), actual.count());
			}
		}
		assertTrue(found > 1_000, "found " + found);
	}

	@Test
	void isUsed() throws ReflectiveOperationException {
		var field = List.of(LevelChunkTicks.class.getDeclaredFields()).stream().filter(any -> any.getType() == Set.class).findFirst()
				.orElseThrow();
		field.setAccessible(true);
		assertInstanceOf(DueTicks.class, field.get(new LevelChunkTicks<String>()));
	}
}
