package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BufferLeftoversTest {
	private static final int BUFFERS = 5;
	private static final int CLEARED = 7;

	private record Step(int reads, boolean[] read, int[] drawn, boolean[] written, boolean covers) {}

	/** What is in the textures, as numbers that stand for everything that led to them. */
	private static final class Textures {
		final int[][] content = new int[2][BUFFERS];
		boolean odd;
		boolean[] swaps = new boolean[BUFFERS];

		int side(int buffer, boolean second) {
			return second != (odd && swaps[buffer]) ? 1 : 0;
		}

		int run(int number, Step step) {
			int seen = number;
			for (int i = 0; i < BUFFERS; i++) {
				if ((step.reads >> i & 1) != 0) {
					seen = Objects.hash(seen, content[side(i, step.read[i])][i]);
				}
			}
			for (int buffer : step.drawn) {
				int side = side(buffer, step.written[buffer]);
				content[side][buffer] = Objects.hash(seen, buffer, step.covers ? 0 : content[side][buffer]);
			}
			return seen;
		}

		void copy(int buffer) {
			content[side(buffer, false)][buffer] = content[side(buffer, true)][buffer];
		}
	}

	/** Without the clears and copies that nobody sees, every program reads the same as with all of them, as Iris does it. */
	@Test
	void nobodySeesWhatIsLeftOut() {
		var random = new Random(118);
		int leftOut = 0;
		for (int round = 0; round < 5000; round++) {
			var second = new boolean[BUFFERS];
			var steps = new ArrayList<Step>();
			pass(random, second, steps);
			world(random, second, steps);
			pass(random, second, steps);
			world(random, second, steps);
			pass(random, second, steps);
			var leftovers = new BufferLeftovers(BUFFERS);
			for (var step : steps) {
				leftovers.read(step.reads, step.read);
				leftovers.draw(step.drawn, step.written, step.covers);
			}
			var cleared = new boolean[BUFFERS];
			var all = new Textures();
			var few = new Textures();
			for (int i = 0; i < BUFFERS; i++) {
				cleared[i] = random.nextBoolean();
				few.swaps[i] = second[i] && !cleared[i] && leftovers.canSwap(i);
			}
			for (int picture = 0; picture < 5; picture++) {
				for (int i = 0; i < BUFFERS; i++) {
					for (int side = 0; side < 2 && cleared[i]; side++) {
						all.content[side][i] = CLEARED;
						if (leftovers.areSeen(i, side == 1)) {
							few.content[side][i] = CLEARED;
						} else {
							leftOut++;
						}
					}
				}
				for (int i = 0; i < steps.size(); i++) {
					assertEquals(all.run(picture * 100 + i, steps.get(i)), few.run(picture * 100 + i, steps.get(i)));
				}
				few.odd = !few.odd;
				for (int i = 0; i < BUFFERS; i++) {
					if (second[i] && !cleared[i]) {
						all.copy(i);
						if (few.swaps[i]) {
							leftOut++;
						} else {
							few.copy(i);
						}
					}
				}
			}
		}
		assertTrue(leftOut > 10000, "hardly anything was left out");
	}

	/** Programs for the whole screen. */
	private static void pass(Random random, boolean[] second, List<Step> steps) {
		var sides = new BufferSides(second, any -> {});
		for (int i = random.nextInt(5); i > 0; i--) {
			var drawn = drawn(random);
			steps.add(new Step(random.nextInt(1 << BUFFERS), sides.read(), drawn, sides.written(drawn), random.nextInt(4) > 0));
			sides.after(drawn, random.nextInt(4) == 0 ? Map.of(random.nextInt(BUFFERS), random.nextBoolean()) : Map.of());
		}
	}

	/** Draws somewhere, and into the same texture that is read. */
	private static void world(Random random, boolean[] second, List<Step> steps) {
		for (int i = random.nextInt(3); i > 0; i--) {
			steps.add(new Step(random.nextInt(1 << BUFFERS), second.clone(), drawn(random), second.clone(), false));
		}
	}

	private static int[] drawn(Random random) {
		return Arrays.stream(random.ints(random.nextInt(4), 0, BUFFERS).toArray()).distinct().toArray();
	}
}
