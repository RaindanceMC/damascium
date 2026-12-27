package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;

/** Light and colour at the corners of a quad, with every number rounded where Minecraft rounds it. */
final class QuadShading {
	final int[] light = new int[4];
	private final int[] color = new int[4];
	private final float[] cornerShade = new float[4];
	private final int[] cornerBytes = new int[4];
	private final int[] cornerLight = new int[4];
	private int tint;

	/** @return those of the last quad, as {@link Quads} stores them */
	int[] colors() {
		return color;
	}

	/** @param color 0xRRGGBB, what all quads get from now on */
	void tint(int color) {
		tint = MeshSink.stored(color);
	}

	/** @param brightness up to 255 */
	void set(int corner, int brightness, int light) {
		color[corner] = tint | brightness << 24;
		this.light[corner] = light;
	}

	/** @param brightness up to 1 */
	void set(int corner, float brightness, int light) {
		set(corner, ARGB.as8BitChannel(brightness) & 0xFF, light);
	}

	/**
	 * The same at all corners.
	 * @param brightness of the side
	 */
	void flat(float brightness, int light) {
		Arrays.fill(color, tint | (ARGB.as8BitChannel(brightness) & 0xFF) << 24);
		Arrays.fill(this.light, light);
	}

	/**
	 * What four blocks make of the corner of a side.
	 * @param own the light in front of the side, for blocks without any
	 */
	void corner(int corner, float shade, int one, int two, int between, int own) {
		cornerLight[corner] = LightCoordsUtil.smoothBlend(two, one, between, own);
		cornerShade[corner] = shade;
		cornerBytes[corner] = ARGB.as8BitChannel(shade);
	}

	/**
	 * From the corners of its side.
	 * @param brightness of that
	 */
	void smooth(PackedQuad quad, float brightness) {
		if (quad.weights == null) {
			for (int i = 0; i < 4; i++) {
				set(i, darker(cornerBytes[quad.corner[i]], brightness), cornerLight[quad.corner[i]]);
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
			set(i, darker(ARGB.as8BitChannel(open), brightness),
					LightCoordsUtil.smoothWeightedBlend(cornerLight[1], cornerLight[0], cornerLight[2], cornerLight[3], ad, ac, bc, bd));
		}
	}

	private static int darker(int shade, float brightness) {
		return Math.clamp((int) (shade * brightness), 0, 255);
	}

	/** @param emission how much light the quad has at least, whatever there is around it */
	void glow(int emission) {
		for (int i = 0; i < 4; i++) {
			light[i] = LightCoordsUtil.lightCoordsWithEmission(light[i], emission);
		}
	}
}
