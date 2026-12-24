package de.raindancer118.damascium.sending;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class TrackingRangeTest {
	/** The comparison in {@code ChunkMap.TrackedEntity.updatePlayer}. */
	private static boolean isSeen(Vec3 way, int range, int chunks) {
		double reach = Math.min(range, chunks * 16);
		return way.x * way.x + way.z * way.z <= reach * reach;
	}

	@Test
	void givesTheSameAnswer() {
		var random = new Random(3);
		int skipped = 0;
		for (int i = 0; i < 2_000_000; i++) {
			int chunks = 2 + random.nextInt(31);
			int range = random.nextInt(8) == 0 ? chunks * 16 : random.nextInt(700);
			double far = random.nextInt(4) == 0 ? chunks * 16 : random.nextInt(4) == 0 ? range : random.nextDouble() * 1200;
			// Often exactly on the edge, or as close to it as numbers get
			far = switch (random.nextInt(4)) {
				case 0 -> Math.nextUp(far);
				case 1 -> Math.nextDown(far);
				default -> far;
			};
			double angle = random.nextInt(3) * Math.PI / 4;
			var way = random.nextBoolean() ? new Vec3(far, random.nextGaussian() * 100, 0)
					: new Vec3(far * Math.cos(angle), 0, -far * Math.sin(angle));
			boolean isTooFar = TrackingRange.isTooFar(way, chunks);
			assertEquals(isSeen(way, range, chunks), isSeen(way, isTooFar ? 0 : range, chunks), way + " " + range + " " + chunks);
			skipped += isTooFar ? 1 : 0;
		}
		assertTrue(skipped > 500_000, "" + skipped);
	}

	@Test
	void leavesNonsenseToMinecraft() {
		assertEquals(false, TrackingRange.isTooFar(new Vec3(Double.NaN, 0, 0), 10));
		assertEquals(true, TrackingRange.isTooFar(new Vec3(Double.POSITIVE_INFINITY, 0, 0), 10));
	}
}
