package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.FramePacing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
	private static final String SWAP = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V";

	@Inject(method = "flipFrame", at = @At(value = "INVOKE", target = SWAP, remap = false))
	private static void damascium$handOver(CallbackInfo ci) {
		FramePacing.handOver();
	}

	@Inject(method = "flipFrame", at = @At(value = "INVOKE", target = SWAP, shift = At.Shift.AFTER, remap = false))
	private static void damascium$catchUp(CallbackInfo ci) {
		FramePacing.catchUp();
	}
}
