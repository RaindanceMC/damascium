package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FramesAhead;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
abstract class WindowMixin {
	/** Adaptive shows a late picture at once instead of waiting for the next turn of the monitor. */
	@WrapOperation(method = "updateVsync", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapInterval(I)V", remap = false))
	private void damascium$adaptive(int interval, Operation<Void> set) {
		boolean canAdapt = GLFW.glfwExtensionSupported("GLX_EXT_swap_control_tear") || GLFW.glfwExtensionSupported("WGL_EXT_swap_control_tear");
		set.call(interval == 1 && Settings.get().adaptiveSync && canAdapt ? -1 : interval);
	}

	@Inject(method = "updateDisplay", at = @At("RETURN"))
	private void damascium$pace(CallbackInfo ci) {
		FramesAhead.next();
	}
}
