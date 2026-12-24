package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What stays from one frame to the next, and for whom. */
class MemoryTest {
	@Test
	void eachEntityCountsForItself() {
		var toy = Toy.moving("\"var.n\": \"var.n + 1\", \"head.sx\": \"var.n\"");
		var one = toy.remembers();
		var other = toy.remembers();
		toy.move(one).move(one).move(one);
		assertEquals(3, toy.head().xScale);
		assertEquals(1, toy.move(other).head().xScale);
		assertEquals(4, toy.move(one).head().xScale);
	}

	@Test
	void someVariablesAreForAll() {
		var toy = Toy.moving(
				"\"global_var.n\": \"global_var.n + 1\", \"global_varb.odd\": \"!global_varb.odd\", \"head.sx\": \"global_var.n\", \"head.visible\": \"global_varb.odd\"");
		toy.move(toy.remembers()).move(toy.remembers());
		assertEquals(2, toy.head().xScale);
		assertFalse(toy.head().visible);
		assertTrue(toy.move(toy.remembers()).head().visible);
	}

	@Test
	void linesSeeWhatTheOnesBeforeThemWrote() {
		var toy = Toy.moving("\"var.a\": \"var.b\", \"var.b\": \"var.a + 1\", \"head.sx\": \"var.a\", \"head.sy\": \"var.b\"");
		var memory = toy.remembers();
		toy.move(memory);
		assertEquals(0, toy.head().xScale);
		assertEquals(1, toy.head().yScale);
		toy.move(memory);
		assertEquals(1, toy.head().xScale);
		assertEquals(2, toy.head().yScale);
	}

	@Test
	void aVariableMayBeWrittenTwice() {
		var toy = Toy.moving("\"var.a\": \"var.a + 1\", \"head.sx\": \"var.a\", \"var.a \": \"var.a * 2\", \"head.sy\": \"var.a\"");
		var memory = toy.remembers();
		toy.move(memory).move(memory);
		assertEquals(3, toy.head().xScale);
		assertEquals(6, toy.head().yScale);
	}

	@Test
	void numbersThatAreNoneDoNotStay() {
		var toy = Toy.moving("\"var.a\": \"if(age > 1, 1 / 0, var.a + 1)\", \"head.sx\": \"var.a\"");
		var memory = toy.remembers();
		EntityMoment.age = 2;
		toy.move(memory);
		assertEquals(0, toy.head().xScale);
		EntityMoment.age = 0;
		assertEquals(1, toy.move(memory).head().xScale);
	}

	/** Minecraft sets some angles in every frame, others never. Those belong to the pack. */
	@Test
	void partsGoOnWhereTheEntityLeftThem() {
		var toy = Toy.moving("\"head.rx\": \"head.rx + 1\"");
		var one = toy.remembers();
		var other = toy.remembers();
		toy.move(one).move(one).move(other);
		assertEquals(1, toy.head().xRot, "Minecraft did not touch it, but it was another one's");
		assertEquals(3, toy.move(one).head().xRot);
		toy.head().xRot = 0.25f;
		assertEquals(1.25f, toy.move(one).head().xRot);
	}

	@Test
	void piecesOfThePackRemember() {
		var toy = Toy.moving(
				"\"nose.tx\": \"nose.tx + 1\", \"head.sx\": \"nose.tx\", \"head.sy\": \"nose.ty\", \"nose.sz\": \"nose.sz * 2\", \"head.sz\": \"nose.sz\"");
		var one = toy.remembers();
		toy.move(one).move(one);
		assertEquals(3, toy.head().xScale);
		assertEquals(2, toy.head().yScale);
		assertEquals(4, toy.head().zScale);
		assertEquals(2, toy.move(toy.remembers()).head().xScale);
	}

	@Test
	void blocksRememberNothing() {
		var toy = Toy.moving("\"var.n\": \"var.n + 1\", \"head.sx\": \"var.n\"");
		assertEquals(1, toy.move(null).move(null).head().xScale);
	}

	@Test
	void whatIsAroundTheEntityCanChange() {
		var toy = Toy.moving("\"render.shadow_size\": \"render.shadow_size * 2\", \"render.leash_offset_y\": \"0.5\"");
		toy.around[EntityOffsets.SHADOW_SIZE.ordinal()] = 0.7;
		toy.move(toy.remembers());
		assertEquals(1.4, toy.around[EntityOffsets.SHADOW_SIZE.ordinal()], 1e-6);
		assertEquals(0.5, toy.around[EntityOffsets.LEASH_OFFSET_Y.ordinal()]);
		assertTrue(toy.rig.changesAround());
	}
}
