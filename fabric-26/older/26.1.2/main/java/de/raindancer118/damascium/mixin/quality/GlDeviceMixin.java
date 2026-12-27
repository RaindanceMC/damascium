package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.opengl.GlDevice;
import de.raindancer118.damascium.Settings;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Vertical sync can be adaptive where the driver allows it. */
@Mixin(GlDevice.class)
abstract class GlDeviceMixin {
	/** Shows a late picture at once instead of waiting for the next turn of the monitor. */
	@ModifyArg(method = "setVsync", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapInterval(I)V"))
	private int damascium$adaptive(int interval) {
		boolean canAdapt = GLFW.glfwExtensionSupported("GLX_EXT_swap_control_tear")
				|| GLFW.glfwExtensionSupported("WGL_EXT_swap_control_tear");
		return interval == 1 && Settings.get().adaptiveSync && canAdapt ? -1 : interval;
	}
}
