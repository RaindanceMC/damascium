package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class CardsTest {
	private static final int INTS = 8;

	private static float v(int[] data, int corner) {
		return Float.intBitsToFloat(data[corner * INTS + 5]);
	}

	@Test
	void theBackHasTheSameCornersTheOtherWayRound() {
		var front = Sprites.upright(Sprites.sprite("wheat"), 1);
		var back = Cards.back(front, Direction.UP);
		for (int corner = 0; corner < 4; corner++) {
			assertEquals(Cards.corner(front, 3 - corner), Cards.corner(back, corner));
		}
		assertArrayEquals(front.getVertices(), Cards.back(back, Direction.SOUTH).getVertices());
	}

	@Test
	void anotherTextureTakesTheSamePlace() {
		var quad = Sprites.upright(Sprites.sprite("wool"), 1);
		var hair = Sprites.sprite("hair");
		var painted = Cards.painted(quad, new Cards.Patch(hair, 0.5F, 0, 1, 1));
		assertEquals(hair, painted.getSprite());
		assertEquals(hair.getU(0.5F), Float.intBitsToFloat(painted.getVertices()[4]), 1e-6);
		assertEquals(hair.getU1(), Float.intBitsToFloat(painted.getVertices()[2 * INTS + 4]), 1e-6);
		assertEquals(hair.getV1(), v(painted.getVertices(), 1), 1e-6);
		assertEquals(new Vector3f(1, 1, 0), Cards.corner(painted, 3));
	}
}
