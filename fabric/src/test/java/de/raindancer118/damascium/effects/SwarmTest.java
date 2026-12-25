package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SwarmTest {
	private static final Mote STAYS = (swarm, i) -> true;

	@Test
	void takesNoMoreThanItMay() {
		var swarm = new Swarm(100);
		for (int i = 0; i < 100; i++) {
			assertEquals(i, swarm.add(STAYS, 10, i, 0, 0));
		}
		assertTrue(swarm.isFull());
		assertEquals(-1, swarm.add(STAYS, 10, 0, 0, 0));
	}

	@Test
	void keepsTheOthersWhenOneIsGone() {
		var swarm = new Swarm(100);
		for (int i = 0; i < 90; i++) {
			int added = swarm.add(i % 3 == 0 ? (all, one) -> false : STAYS, 10, i, 2 * i, 0);
			swarm.state[added] = i;
			swarm.sprite[added] = 7L * i;
		}
		swarm.tick();
		assertEquals(60, swarm.count);
		Set<Integer> left = new HashSet<>();
		for (int i = 0; i < swarm.count; i++) {
			int number = swarm.state[i];
			assertTrue(number % 3 != 0 && left.add(number));
			assertEquals(number, swarm.x[i]);
			assertEquals(2 * number, swarm.y[i]);
			assertEquals(7L * number, swarm.sprite[i]);
		}
	}

	@Test
	void everythingEnds() {
		var swarm = new Swarm(10);
		swarm.add(STAYS, 5, 0, 0, 0);
		for (int i = 0; i < 5; i++) {
			swarm.tick();
			assertEquals(1, swarm.count);
		}
		swarm.tick();
		assertEquals(0, swarm.count);
	}

	@Test
	void remembersWhereItWas() {
		var swarm = new Swarm(10);
		int one = swarm.add((all, i) -> {
			all.move(i);
			return true;
		}, 5, 1, 2, 3);
		swarm.speed(one, 0.5F, 0, -1);
		swarm.tick();
		assertEquals(1, swarm.oldX[one]);
		assertEquals(1.5, swarm.x[one]);
		assertEquals(3, swarm.oldZ[one]);
		assertEquals(2, swarm.z[one]);
	}

	@Test
	void whatComesBetweenTicksIsOnlyDrawnAfterTheNext() {
		var swarm = new Swarm(256);
		swarm.write(0, 0, 0);
		assertEquals(0, swarm.written);
		for (int i = 0; i < 100; i++) {
			swarm.add((all, one) -> true, 20, 0, 0, 0);
		}
		assertEquals(0, swarm.written);
		swarm.write(0, 0, 0);
		assertEquals(100, swarm.written);
		swarm.clear();
		assertEquals(0, swarm.written);
	}
}
