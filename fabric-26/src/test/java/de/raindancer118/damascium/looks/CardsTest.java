package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class CardsTest {
	@Test
	void theBackHasTheSameCornersTheOtherWayRound() {
		var front = Sprites.upright(Sprites.sprite("wheat"), 1);
		var back = Cards.back(front, Direction.UP);
		for (int corner = 0; corner < 4; corner++) {
			assertEquals(Cards.corner(front, 3 - corner), Cards.corner(back, corner));
			assertEquals(front.packedUV(3 - corner), back.packedUV(corner));
		}
		assertEquals(front, Cards.back(back, Direction.SOUTH));
	}

	@Test
	void anotherTextureTakesTheSamePlace() {
		var quad = Sprites.upright(Sprites.sprite("wool"), 1);
		var hair = Sprites.sprite("hair");
		var painted = Cards.painted(quad, new Cards.Patch(hair, 0.5F, 0, 1, 1));
		assertEquals(hair, Paint.sprite(painted));
		assertFalse(Paint.isShaded(painted));
		assertEquals(hair.getU(0.5F), UVPair.unpackU(painted.packedUV(0)), 1e-6);
		assertEquals(hair.getU1(), UVPair.unpackU(painted.packedUV(2)), 1e-6);
		assertEquals(hair.getV1(), UVPair.unpackV(painted.packedUV(1)), 1e-6);
		assertEquals(new Vector3f(1, 1, 0), Cards.corner(painted, 3));
	}
}
