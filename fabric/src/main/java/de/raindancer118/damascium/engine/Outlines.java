package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;

/**
 * The layer with the outlines of glowing things. Minecraft lays it over every picture, even with nothing in it: docs/PROOF.md,
 * lemma 27.
 */
public final class Outlines {
	/** Off only to compare. */
	public static boolean on = true;
	private static final int NONE = -1;
	/** The framebuffer of the layer as long as nobody has touched it since it was cleared. */
	private static int empty = NONE;

	private Outlines() {
	}

	/** Minecraft is done clearing the layer. */
	public static void cleared(int framebuffer) {
		empty = framebuffer;
	}

	/** Somebody may draw into a framebuffer from now on. */
	public static void bound(int framebuffer) {
		if (framebuffer == empty) {
			empty = NONE;
		}
	}

	/** Somebody asked for the layer and may do anything with it. */
	public static void asked() {
		empty = NONE;
	}

	public static boolean isEmpty(int framebuffer) {
		return framebuffer == empty;
	}

	/** Instead of laying an empty one over the picture. */
	public static void leaveOut(int width, int height) {
		GlStateManager._disableDepthTest();
		GlStateManager._depthMask(true);
		GlStateManager._colorMask(true, true, true, true);
		GlStateManager._viewport(0, 0, width, height);
	}
}
