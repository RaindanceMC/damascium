package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class PortalsTest {
	private static final int LIFE = 30;
	private static final float WAY = 1.7F;

	/** Whoever sees one end anywhere else sees it vanish in the air, or come out at the back. */
	@Test
	void eachEndsAtThePortalAndNeverBehindIt() {
		for (var side : Direction.values()) {
			var swarm = new Swarm(1);
			int i = Portals.add(swarm, side, WAY, LIFE, WAY * side.getStepX(), WAY * side.getStepY(), WAY * side.getStepZ());
			double before = WAY;
			for (swarm.age[i] = 1; swarm.age[i] <= LIFE; swarm.age[i]++) {
				Portals.pull(swarm, i);
				double left = swarm.x[i] * side.getStepX() + swarm.y[i] * side.getStepY() + swarm.z[i] * side.getStepZ();
				assertTrue(left > -1E-3, side + " is behind it: " + left);
				assertTrue(left < before, side + " goes away again");
				before = left;
			}
			assertEquals(0, before, 0.01, side.toString());
		}
	}

	/** Otherwise it could get into the frame, or into the next room. */
	@Test
	void theSpiralIsNarrow() {
		var swarm = new Swarm(1);
		int i = Portals.add(swarm, Direction.EAST, WAY, LIFE, WAY, 0, 0);
		for (swarm.age[i] = 1; swarm.age[i] <= LIFE; swarm.age[i]++) {
			Portals.pull(swarm, i);
			assertTrue(Math.hypot(swarm.y[i], swarm.z[i]) < 0.25, "at " + swarm.y[i] + ", " + swarm.z[i]);
		}
	}
}
