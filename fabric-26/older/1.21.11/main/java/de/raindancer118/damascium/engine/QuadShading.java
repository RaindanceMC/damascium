package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.ARGB;

/**
 * Light and colour at the corners of a quad, with every number rounded where Minecraft rounds it. Here that is once, after a corner got as
 * dark as it is.
 */
final class QuadShading {
	/** As {@link Quads} stores them. */
	final int[] color = new int[4];
	final int[] light = new int[4];
	private final float[] cornerShade = new float[4];
	private final int[] cornerLight = new int[4];
	private float red;
	private float green;
	private float blue;

	/** @param color 0xRRGGBB, what all quads get from now on */
	void tint(int color) {
		red = ARGB.redFloat(color);
		green = ARGB.greenFloat(color);
		blue = ARGB.blueFloat(color);
	}

	private int dark(float brightness) {
		return ARGB.as8BitChannel(brightness * red) & 0xFF | (ARGB.as8BitChannel(brightness * green) & 0xFF) << 8
				| (ARGB.as8BitChannel(brightness * blue) & 0xFF) << 16 | 0xFF000000;
	}

	/** @param brightness up to 1 */
	void set(int corner, float brightness, int light) {
		color[corner] = dark(brightness);
		this.light[corner] = light;
	}

	/**
	 * The same at all corners.
	 * @param brightness of the side
	 */
	void flat(float brightness, int light) {
		Arrays.fill(color, dark(brightness));
		Arrays.fill(this.light, light);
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
	 * @param brightness of that
	 */
	void smooth(PackedQuad quad, float brightness) {
		if (quad.weights == null) {
			for (int i = 0; i < 4; i++) {
				set(i, cornerShade[quad.corner[i]] * brightness, cornerLight[quad.corner[i]]);
			}
			return;
		}
		// The order of the sums is Minecraft's, too
		for (int i = 0; i < 4; i++) {
			float ac = quad.weights[4 * i];
			float ad = quad.weights[4 * i + 1];
			float bc = quad.weights[4 * i + 2];
			float bd = quad.weights[4 * i + 3];
			float open = Math.clamp(cornerShade[1] * ad + cornerShade[0] * ac + cornerShade[2] * bc + cornerShade[3] * bd, 0.0F, 1.0F);
			set(i, open * brightness, between(16, ad, ac, bc, bd) << 16 | between(0, ad, ac, bc, bd));
		}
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
