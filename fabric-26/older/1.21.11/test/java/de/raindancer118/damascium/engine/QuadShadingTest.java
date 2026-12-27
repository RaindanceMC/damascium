package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import net.minecraft.util.ARGB;
import org.junit.jupiter.api.Test;

/** Colours that differ only in how dark their corners are fit into fewer numbers, see {@link QuadShapes}. */
class QuadShadingTest {
	/** What is left of the light on each side of a block. */
	private static final float[] SIDES = {1, 0.8F, 0.6F, 0.5F};
	private static final float[] SIDES_IN_THE_NETHER = {0.9F, 0.8F, 0.6F};
	/** None, greys, plants in many biomes, water, redstone, stems, and some that nobody has. */
	private static final int[] TINTS = {0xFFFFFF, 0x808080, 0x91BD59, 0x77AB2F, 0x48B518, 0x619961, 0x80A755, 0xBFB755, 0x59C93C, 0x8EB971,
		0x6A7039, 0x90814D, 0x3F76E4, 0x3D57D6, 0x617B64, 0x4C6559, 0xFF3200, 0x4B0000, 0xE0C71C, 0x208030, 0x00FF00, 0xFFFFFE, 0x010203,
		0};
	private static final int RANDOM_TINTS = 200;

	private final QuadShading shades = new QuadShading();
	private final float[] brightness = new float[4];
	private final Random random = new Random(4);
	private int quads;
	private int shared;

	/** @return what four blocks leave of the light at a corner, each of which lets all of it through or a fifth */
	private static List<Float> open() {
		var all = new TreeSet<Float>();
		for (int dark = 0; dark < 16; dark++) {
			float sum = 0;
			for (int block = 0; block < 4; block++) {
				sum += (dark >> block & 1) == 0 ? 1 : 0.2F;
			}
			all.add(sum * 0.25F);
		}
		return new ArrayList<>(all);
	}

	private void draw(int tint) {
		shades.tint(tint);
		for (int i = 0; i < 4; i++) {
			shades.set(i, brightness[i], 0);
		}
		check(tint);
	}

	private void check(int tint) {
		int[] colors = shades.colors();
		int same = 0;
		for (int i = 0; i < 4; i++) {
			int color = colors[i];
			same += (color & 0xFFFFFF) == (colors[0] & 0xFFFFFF) ? 1 : 0;
			for (int channel = 0; channel < 3; channel++) {
				float share = (tint >> 16 - 8 * channel & 0xFF) / 255.0F;
				int theirs = ARGB.as8BitChannel(brightness[i] * share) & 0xFF;
				// What terrain.vsh makes of it
				int ours = (color >> 8 * channel & 0xFF) * (color >>> 24) / 255;
				if (theirs != ours) {
					assertEquals(theirs, ours, "%06X at %f".formatted(tint, brightness[i]));
				}
			}
		}
		quads++;
		shared += same == 4 ? 1 : 0;
	}

	/** Every way in which a whole side can be lit, with each tint. */
	@Test
	void wholeSidesHaveOneColor() {
		drawWholeSides(SIDES);
		assertTrue(shared > quads * 0.999, shared + " of " + quads);
	}

	/** Some tints find no brightness that goes with nine tenths. */
	@Test
	void nearlyAllHaveOneColorInTheNether() {
		drawWholeSides(SIDES_IN_THE_NETHER);
		assertTrue(shared > quads * 0.97, shared + " of " + quads);
	}

	private void drawWholeSides(float[] sides) {
		var open = open();
		int count = open.size();
		for (int i = 0; i < TINTS.length + RANDOM_TINTS; i++) {
			int tint = i < TINTS.length ? TINTS[i] : random.nextInt(1 << 24);
			for (float side : sides) {
				for (int way = 0; way < count * count * count * count; way++) {
					for (int corner = 0, left = way; corner < 4; corner++, left /= count) {
						brightness[corner] = open.get(left % count) * side;
					}
					draw(tint);
				}
			}
		}
	}

	/** Faces that do not fill their side have something in between at their corners. */
	@Test
	void anyBrightnessIsRight() {
		for (int i = 0; i < 500_000; i++) {
			for (int corner = 0; corner < 4; corner++) {
				brightness[corner] = random.nextFloat();
			}
			draw(i % 2 == 0 ? TINTS[random.nextInt(TINTS.length)] : random.nextInt(1 << 24));
		}
	}

	/** Whatever was changed last, and in which order, nothing is left of the quad before. */
	@Test
	void nothingIsLeftOfTheLastOne() {
		int tint = TINTS[2];
		shades.tint(tint);
		for (int i = 0; i < 100_000; i++) {
			switch (random.nextInt(3)) {
				case 0 -> {
					int corner = random.nextInt(4);
					brightness[corner] = random.nextFloat();
					shades.set(corner, brightness[corner], 0);
				}
				case 1 -> {
					Arrays.fill(brightness, random.nextFloat());
					shades.flat(brightness[0], 0);
				}
				default -> {
					tint = TINTS[random.nextInt(TINTS.length)];
					shades.tint(tint);
				}
			}
			check(tint);
		}
	}
}
