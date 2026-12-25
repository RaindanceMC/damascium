package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PaintTest {
	@Test
	void picksFromDarkToBright() {
		var pixels = new int[] {0x0000FF, 0xFFFFFF, 0x000000, 0x00FF00, 0x123456};
		assertArrayEquals(new int[] {0x000000, 0x0000FF, 0x00FF00, 0xFFFFFF}, Paint.pick(pixels, 4, 4));
	}

	@Test
	void anInvisibleTextureIsWhite() {
		assertArrayEquals(new int[] {0xFFFFFF}, Paint.pick(new int[4], 0, 16));
	}

	@Test
	void mixesEveryColorByItself() {
		assertEquals(0x804020, Paint.mix(0x000000, 0xFF8040, 0.5F));
		assertEquals(0x102030, Paint.mix(0x102030, 0xFFFFFF, 0));
		assertEquals(0x102030, Paint.multiply(0x102030, 0xFFFFFF));
		assertEquals(0, Paint.multiply(0x102030, 0));
	}
}
