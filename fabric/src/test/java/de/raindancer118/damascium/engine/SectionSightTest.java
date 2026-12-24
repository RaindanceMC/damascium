package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Random;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class SectionSightTest {
	private static long minecraft(long[] solid) {
		var graph = new VisGraph();
		for (int i = 0; i < 4096; i++) {
			if ((solid[i >> 6] >>> i & 1) != 0) {
				graph.setOpaque(new BlockPos(i & 15, i >> 8, i >> 4 & 15));
			}
		}
		var set = graph.resolve();
		long sight = 0;
		for (var from : Direction.values()) {
			for (var to : Direction.values()) {
				if (set.visibilityBetween(from, to)) {
					sight |= 1L << from.ordinal() * 6 + to.ordinal();
				}
			}
		}
		return sight;
	}

	@Test
	void agreesWithMinecraft() {
		var random = new Random(7);
		for (int run = 0; run < 400; run++) {
			long[] solid = new long[64];
			double share = random.nextDouble();
			for (int i = 0; i < 4096; i++) {
				if (random.nextDouble() < share) {
					solid[i >> 6] |= 1L << i;
				}
			}
			// Tunnels through mostly solid ground, the case that matters
			for (int tunnel = random.nextInt(6); tunnel > 0; tunnel--) {
				int[] at = {random.nextInt(16), random.nextInt(16), random.nextInt(16)};
				int axis = random.nextInt(3);
				for (at[axis] = 0; at[axis] < 16; at[axis]++) {
					int i = at[1] << 8 | at[2] << 4 | at[0];
					solid[i >> 6] &= ~(1L << i);
				}
			}
			assertEquals(minecraft(solid), SectionSight.through(solid), "run " + run);
		}
	}

	@Test
	void followsWindingCaves() {
		var random = new Random(8);
		for (int run = 0; run < 400; run++) {
			long[] solid = new long[64];
			Arrays.fill(solid, -1);
			for (int cave = 1 + random.nextInt(4); cave > 0; cave--) {
				int[] at = {random.nextInt(16), random.nextInt(16), random.nextInt(16)};
				for (int step = random.nextInt(300); step > 0; step--) {
					int i = at[1] << 8 | at[2] << 4 | at[0];
					solid[i >> 6] &= ~(1L << i);
					int axis = random.nextInt(3);
					at[axis] = Math.clamp(at[axis] + (random.nextBoolean() ? 1 : -1), 0, 15);
				}
			}
			assertEquals(minecraft(solid), SectionSight.through(solid), "run " + run);
		}
	}

	@Test
	void solidGroundHidesEverything() {
		long[] solid = new long[64];
		Arrays.fill(solid, -1);
		assertEquals(0, SectionSight.through(solid));
		assertEquals(Grid.OPEN, SectionSight.through(new long[64]));
	}
}
