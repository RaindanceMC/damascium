package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The wall has to stand wherever terrain could be seen behind it. */
class EdgeSlicesTest {
	private static final float BEGIN = 100;

	private final EdgeSlices slices = new EdgeSlices();
	private final Random random = new Random(26);

	private float between(float low, float high) {
		return low + random.nextFloat() * (high - low);
	}

	private boolean isInside(double x, double y, double z) {
		int slice = (int) Math.floor(Math.atan2(z, x) * EdgeSlices.PER_TURN) & EdgeSlices.COUNT - 1;
		double slope = y / Math.sqrt(x * x + z * z) * EdgeSlices.STEPS;
		return slices.slopes[slice] <= slope && slope <= slices.slopes[EdgeSlices.COUNT + slice];
	}

	@Test
	void everyPlaceBehindTheWallIsInside() {
		int checked = 0;
		for (int i = 0; i < 20_000; i++) {
			slices.clear(BEGIN, 30);
			float x = between(-150, 150);
			float y = between(-90, 90);
			float z = between(-150, 150);
			float wide = between(0, 16);
			float high = between(0, 16);
			slices.add(x, y, z, x + wide, y + high, z + wide);
			for (int point = 0; point < 10; point++) {
				float atX = between(x, x + wide);
				float atY = between(y, y + high);
				float atZ = between(z, z + wide);
				if (atX * atX + atZ * atZ > BEGIN * BEGIN) {
					checked++;
					assertTrue(isInside(atX, atY, atZ), atX + " " + atY + " " + atZ);
				}
			}
		}
		assertTrue(checked > 10_000);
	}

	@Test
	void whatIsNearNeedsNoWall() {
		slices.clear(BEGIN, 30);
		slices.add(40, 0, 40, 56, 16, 56);
		assertEquals(Integer.MAX_VALUE, slices.slopes[16]);
	}

	/** The ground below water belongs to that water. */
	@Test
	void theWallEndsAtTheSea() {
		slices.clear(BEGIN, -10);
		slices.add(100, -80, 0, 116, 0, 16);
		assertEquals(Math.floor(-12 / BEGIN * EdgeSlices.STEPS), slices.slopes[0]);
	}
}
