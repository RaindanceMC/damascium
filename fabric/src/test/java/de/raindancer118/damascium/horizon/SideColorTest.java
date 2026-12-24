package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** What it has to be is in docs/proof/horizon.md, 5. */
class SideColorTest {
	private static final int WHITE = 0xFFFFFF;
	private static final int SIDE = 16;

	private final Random random = new Random(9);

	private static double light(int number) {
		return Math.pow(number / 255.0, 2.2);
	}

	private static TextureMean plain(int red, int green, int blue, int alpha, boolean blends) {
		return TextureMean.of((x, y) -> alpha << 24 | blue << 16 | green << 8 | red, 0, 0, SIDE, SIDE, blends);
	}

	@Test
	void oneColorStaysAsItIs() {
		for (int i = 0; i < 256; i++) {
			int color = SideColor.NONE.with(plain(i, 255 - i, i / 2, 255, false), 1, false).color(WHITE, 1);
			assertEquals(i | 255 - i << 8 | i / 2 << 16, color);
		}
	}

	@Test
	void theMeanIsTheOneOfTheLight() {
		var texels = new int[SIDE * SIDE];
		double light = 0;
		int count = 0;
		for (int i = 0; i < texels.length; i++) {
			int red = random.nextInt(256);
			boolean isHole = random.nextInt(3) == 0;
			texels[i] = (isHole ? 20 : 255) << 24 | red;
			light += isHole ? 0 : light(red);
			count += isHole ? 0 : 1;
		}
		var mean = TextureMean.of((x, y) -> texels[y * SIDE + x], 0, 0, SIDE, SIDE, false);
		assertEquals((double) count / texels.length, mean.coverage(), 1E-6);
		assertEquals(light / count, mean.red(), 1E-5);
		assertEquals(255 * Math.pow(light / count, 1 / 2.2), SideColor.NONE.with(mean, 1, false).color(WHITE, 1) & 0xFF, 0.6);
	}

	/** Then it does not matter whether the texels are darkened before they are added up or after that. */
	@Test
	void tintAndShadeWorkLikeOnTheTexelsThemselves() {
		for (int round = 0; round < 100; round++) {
			int first = random.nextInt(256);
			int second = random.nextInt(256);
			int tint = random.nextInt(256);
			double shade = 0.8;
			var mean = TextureMean.of((x, y) -> 0xFF000000 | ((x + y & 1) == 0 ? first : second), 0, 0, SIDE, SIDE, false);
			int color = SideColor.NONE.with(mean, 1, true).color(tint << 16, TextureMean.light((float) shade)) & 0xFF;
			double expected = (light(first) + light(second)) / 2 * light(tint) * Math.pow(shade, 2.2);
			assertEquals(255 * Math.pow(expected, 1 / 2.2), color, 0.7);
		}
	}

	/** Like the green edge on the side of a block of grass. */
	@Test
	void whatLiesAboveHidesItsPart() {
		var dirt = plain(100, 50, 0, 255, false);
		var grass = TextureMean.of((x, y) -> y < 4 ? 0xFF808080 : 0, 0, 0, SIDE, SIDE, false);
		var side = SideColor.NONE.with(dirt, 1, false).with(grass, 1, true);
		assertTrue(side.isTinted());
		assertEquals(1, side.coverage());
		assertEquals(0.75 * light(100), side.red(), 1E-5);
		assertEquals(0.25 * light(128), side.tintedRed(), 1E-5);
		assertFalse(SideColor.NONE.with(dirt, 1, false).isTinted());
		assertEquals(SideColor.NONE, SideColor.NONE.with(plain(1, 2, 3, 0, false), 1, true));
	}

	@Test
	void whatBlendsCountsByHowMuchItHides() {
		assertEquals(51 / 255.0, plain(9, 9, 9, 51, true).coverage(), 1E-6);
		assertEquals(0.5, SideColor.NONE.with(plain(9, 9, 9, 255, true), 0.5F, false).coverage(), 1E-6);
	}
}
