package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.Util;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL45C;

/** Gets the finished picture into the window. Minecraft draws it there once more, a plain copy is less work and shows the same. */
public final class WindowCopy {
	public static boolean on = true;

	private static Boolean usable;
	private static boolean covered;

	private WindowCopy() {}

	/** @return false if the picture has to be stretched or the driver lacks the copy, then nothing happened */
	public static boolean show(RenderTarget picture, int width, int height) {
		if (usable == null) {
			var can = GL.getCapabilities();
			// Others had to work around this copy with Intel's driver for Windows
			boolean risky = Util.getPlatform() == Util.OS.WINDOWS && GL11C.glGetString(GL11C.GL_VENDOR).contains("Intel");
			usable = !risky && (can.OpenGL45 || can.GL_ARB_direct_state_access);
		}
		covered = on && usable && picture.width == width && picture.height == height;
		if (!covered) {
			return false;
		}
		GL45C.glBlitNamedFramebuffer(picture.frameBufferId, 0, 0, 0, width, height, 0, 0, width, height, GL11C.GL_COLOR_BUFFER_BIT,
				GL11C.GL_NEAREST);
		// What the next frame finds after Minecraft's own way
		GlStateManager._disableDepthTest();
		GlStateManager._disableBlend();
		GlStateManager._depthMask(true);
		GlStateManager._colorMask(true, true, true, true);
		GlStateManager._viewport(0, 0, width, height);
		return true;
	}

	/** Whether Minecraft may skip clearing the window before the next frame, because that frame covers it completely. */
	public static boolean isCovered() {
		return covered;
	}
}
