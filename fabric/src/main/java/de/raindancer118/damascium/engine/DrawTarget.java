package de.raindancer118.damascium.engine;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL30C;

/** Where Minecraft draws to right now. Asking the driver would make it finish everything that is still queued. */
public final class DrawTarget {
	private static int bound;

	private DrawTarget() {}

	public static void bound(int target, int framebuffer) {
		if (target != GL30C.GL_READ_FRAMEBUFFER) {
			bound = framebuffer;
		}
	}

	/** @return false if another picture than the player's is drawn, like that of a panorama or a second camera */
	public static boolean isMain() {
		return bound == Minecraft.getInstance().getMainRenderTarget().frameBufferId;
	}
}
