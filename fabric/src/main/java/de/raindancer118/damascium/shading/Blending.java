package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL40C.*;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.shaders.Blend;
import de.raindancer118.damascium.shaders.Program;
import org.lwjgl.opengl.ARBDrawBuffersBlend;

/** How the colors of a program mix with what is there. Minecraft does not hear about it, so its own state stays true. */
final class Blending {
	private Blending() {}

	/** For programs that fill the screen: they replace what is there unless the pack says something else. */
	static void replace(Program program) {
		if (program.blend == null) {
			glDisable(GL_BLEND);
		}
		apply(program);
	}

	/** @return whether anything differs from what Minecraft set, {@link #restore} has to follow then */
	static boolean apply(Program program) {
		if (program.blend != null) {
			if (program.blend.equals(Blend.OFF)) {
				glDisable(GL_BLEND);
			} else {
				glEnable(GL_BLEND);
				glBlendFuncSeparate(program.blend.source(), program.blend.target(), program.blend.sourceAlpha(),
						program.blend.targetAlpha());
			}
		}
		if (!program.bufferBlends.isEmpty()) {
			applyPerBuffer(program);
		}
		return program.blend != null || !program.bufferBlends.isEmpty();
	}

	private static void applyPerBuffer(Program program) {
		for (int i = 0; i < program.drawBuffers.length; i++) {
			var blend = program.bufferBlends.get(program.drawBuffers[i]);
			if (blend == null) {
				continue;
			}
			if (blend.equals(Blend.OFF)) {
				glDisablei(GL_BLEND, i);
			} else {
				glEnablei(GL_BLEND, i);
				ARBDrawBuffersBlend.glBlendFuncSeparateiARB(i, blend.source(), blend.target(), blend.sourceAlpha(), blend.targetAlpha());
			}
		}
	}

	/** Back to what Minecraft has set, for all buffers. */
	static void restore() {
		var game = GlStateManager.BLEND;
		if (game.mode.enabled) {
			glEnable(GL_BLEND);
		} else {
			glDisable(GL_BLEND);
		}
		glBlendFuncSeparate(game.srcRgb, game.dstRgb, game.srcAlpha, game.dstAlpha);
	}

	/** @param to gets what Minecraft has set, zeros if nothing blends */
	static void current(int[] to) {
		var game = GlStateManager.BLEND;
		boolean on = game.mode.enabled;
		to[0] = on ? game.srcRgb : 0;
		to[1] = on ? game.dstRgb : 0;
		to[2] = on ? game.srcAlpha : 0;
		to[3] = on ? game.dstAlpha : 0;
	}
}
