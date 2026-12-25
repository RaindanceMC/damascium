package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import de.raindancer118.damascium.platform.Platform;

/** Draws over the whole screen without telling Minecraft, and leaves everything as Minecraft thinks it is. */
public final class ScreenQuad {
	/** Veil binds framebuffers of its own before some draws, and does not tell Minecraft. */
	private static final boolean HAS_VEIL = Platform.isLoaded("veil");
	/** A vertex array without anything in it, the corners come from their numbers. */
	private static int vertices;
	/** The framebuffer that is bound, -1 if somebody else may have changed it. */
	private static int bound = -1;

	private ScreenQuad() {}

	/** Before one or more of {@link #draw}. */
	static void start() {
		if (vertices == 0) {
			vertices = glCreateVertexArrays();
		}
		glDisable(GL_DEPTH_TEST);
		glDisable(GL_CULL_FACE);
		glDisable(GL_BLEND);
		glColorMask(true, true, true, true);
		BufferUploader.invalidate();
		glBindVertexArray(vertices);
	}

	static void draw() {
		glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
	}

	static void stop() {
		bound = -1;
		glBindVertexArray(0);
		glUseProgram(0);
		enable(GL_DEPTH_TEST, GlStateManager.DEPTH.mode.enabled);
		enable(GL_CULL_FACE, GlStateManager.CULL.enable.enabled);
		var mask = GlStateManager.COLOR_MASK;
		glColorMask(mask.red, mask.green, mask.blue, mask.alpha);
		Blending.restore();
	}

	private static void enable(int what, boolean on) {
		if (on) {
			glEnable(what);
		} else {
			glDisable(what);
		}
	}

	/** Only does something if another framebuffer was bound before. */
	static void bind(Buffers.Surface surface) {
		int id = surface.id();
		if (bound != id || HAS_VEIL) {
			glBindFramebuffer(GL_FRAMEBUFFER, id);
			GlStateManager._viewport(0, 0, surface.width, surface.height);
			bound = id;
		}
	}

	/** Somebody else bound a framebuffer or may have done so. */
	public static void forgetBinding() {
		bound = -1;
	}
}
