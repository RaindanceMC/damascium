package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.ARGB;

/**
 * Light and colour at the corners of a quad, with every number rounded where Minecraft rounds it. Here that is once, after a corner got as
 * dark as it is. Corners that differ only in that still get one colour if possible, because then the quad fits into fewer numbers, see
 * {@link QuadShapes} and lemma O6 of docs/proof/older.md.
 */
final class QuadShading {
	private static final int WHITE = 0xFFFFFF;
	private static final int BRIGHTEST = 255;

	final int[] light = new int[4];
	private final int[] color = new int[4];
	private final float[] cornerShade = new float[4];
	private final int[] cornerLight = new int[4];
	private final float[] brightness = new float[4];
	/** Whether {@link #color} fits to {@link #brightness}. */
	private boolean isPainted;
	private float red;
	private float green;
	private float blue;
	private boolean isGrey;

	/** @return those of the last quad, as {@link Quads} stores them */
	int[] colors() {
		if (!isPainted) {
			isPainted = true;
			paint();
		}
		return color;
	}

	/** @param color 0xRRGGBB, what all quads get from now on */
	void tint(int color) {
		red = ARGB.redFloat(color);
		green = ARGB.greenFloat(color);
		blue = ARGB.blueFloat(color);
		isGrey = red == green && green == blue;
		isPainted = false;
	}

	/** The colour of a corner as Minecraft has it. */
	private int dark(float brightness) {
		return as8Bit(brightness * red) | as8Bit(brightness * green) << 8 | as8Bit(brightness * blue) << 16;
	}

	private static int as8Bit(float number) {
		return ARGB.as8BitChannel(number) & 0xFF;
	}

	/** @param brightness up to 1 */
	void set(int corner, float brightness, int light) {
		this.brightness[corner] = brightness;
		this.light[corner] = light;
		isPainted = false;
	}

	/**
	 * The same at all corners.
	 * @param brightness of the side
	 */
	void flat(float brightness, int light) {
		Arrays.fill(this.brightness, brightness);
		Arrays.fill(this.light, light);
		isPainted = false;
	}

	/** Colours for {@link #brightness}. The shader multiplies both and rounds down. */
	private void paint() {
		for (int i = 0; i < 4; i++) {
			color[i] = isGrey ? WHITE | as8Bit(brightness[i] * red) << 24 : dark(brightness[i]);
		}
		if (!isGrey && !share()) {
			for (int i = 0; i < 4; i++) {
				color[i] |= BRIGHTEST << 24;
			}
		}
	}

	/** @return whether there is one colour that gives all four of them with some brightness each, which is in {@link #color} then */
	private boolean share() {
		float most = Math.max(Math.max(brightness[0], brightness[1]), Math.max(brightness[2], brightness[3]));
		if (most == 0) {
			return false;
		}
		// The first try is nearly the tint itself, and four of five times it fits
		for (int bright = Math.round(BRIGHTEST * most); bright <= BRIGHTEST; bright++) {
			int one = Math.round(bright * brightness[0] / most);
			int two = Math.round(bright * brightness[1] / most);
			int three = Math.round(bright * brightness[2] / most);
			int four = Math.round(bright * brightness[3] / most);
			int red = channel(0, one, two, three, four);
			int green = red < 0 ? -1 : channel(8, one, two, three, four);
			int blue = green < 0 ? -1 : channel(16, one, two, three, four);
			if (blue >= 0) {
				int all = red | green << 8 | blue << 16;
				color[0] = all | one << 24;
				color[1] = all | two << 24;
				color[2] = all | three << 24;
				color[3] = all | four << 24;
				return true;
			}
		}
		return false;
	}

	/** @return a number that gives this part of all colours, or -1 */
	private int channel(int shift, int one, int two, int three, int four) {
		int a = color[0] >> shift & 0xFF;
		int b = color[1] >> shift & 0xFF;
		int c = color[2] >> shift & 0xFF;
		int d = color[3] >> shift & 0xFF;
		int least = Math.max(Math.max(least(a, one), least(b, two)), Math.max(least(c, three), least(d, four)));
		return least <= 255 && least * one / 255 == a && least * two / 255 == b && least * three / 255 == c && least * four / 255 == d
				? least
				: -1;
	}

	/** @return the smallest number that makes at least the product, more than 255 if there is none */
	private static int least(int product, int bright) {
		return bright == 0 ? product == 0 ? 0 : 256 : (255 * product + bright - 1) / bright;
	}

	/**
	 * What four blocks make of the corner of a side.
	 * @param own the light in front of the side, for blocks without any
	 */
	void corner(int corner, float shade, int one, int two, int between, int own) {
		cornerLight[corner] = (one == 0 ? own : one) + (two == 0 ? own : two) + (between == 0 ? own : between) + own >> 2 & Region.LIGHT;
		cornerShade[corner] = shade;
	}

	/**
	 * From the corners of its side.
	 * @param side how bright that is
	 */
	void smooth(PackedQuad quad, float side) {
		for (int i = 0; i < 4; i++) {
			if (quad.weights == null) {
				brightness[i] = cornerShade[quad.corner[i]] * side;
				light[i] = cornerLight[quad.corner[i]];
				continue;
			}
			float ac = quad.weights[4 * i];
			float ad = quad.weights[4 * i + 1];
			float bc = quad.weights[4 * i + 2];
			float bd = quad.weights[4 * i + 3];
			// The order of the sums is Minecraft's, too
			float open = Math.clamp(cornerShade[1] * ad + cornerShade[0] * ac + cornerShade[2] * bc + cornerShade[3] * bd, 0.0F, 1.0F);
			brightness[i] = open * side;
			light[i] = between(16, ad, ac, bc, bd) << 16 | between(0, ad, ac, bc, bd);
		}
		isPainted = false;
	}

	private int between(int shift, float ad, float ac, float bc, float bd) {
		return (int) ((cornerLight[1] >> shift & 0xFF) * ad + (cornerLight[0] >> shift & 0xFF) * ac + (cornerLight[2] >> shift & 0xFF) * bc
				+ (cornerLight[3] >> shift & 0xFF) * bd) & 0xFF;
	}

	/** @param emission how much light the quad has at least, whatever there is around it */
	void glow(int emission) {
		for (int i = 0; i < 4; i++) {
			light[i] = LightTexture.lightCoordsWithEmission(light[i], emission);
		}
	}
}
