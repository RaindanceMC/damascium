package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.engine.FramePacing;
import de.raindancer118.damascium.start.DriverThread;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks where a finished frame goes to the graphics card, so that {@link FramePacing} can keep further ones from piling up behind it. */
@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
	private static final String SWAP = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V";

	@Inject(method = "initRenderer", at = @At("TAIL"))
	private static void damascium$stopDriverThread(CallbackInfo ci) {
		DriverThread.stop();
	}

	/**
	 * Minecraft asks for events before the swap and again behind it, and does nothing in between that could depend on them. Once is enough,
	 * see docs/PROOF.md, lemma 49. Mods that handle events themselves may have taken this call away.
	 */
	@WrapWithCondition(
			method = "flipFrame",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents()V", ordinal = 0),
			require = 0)
	private static boolean damascium$asksForEvents() {
		return false;
	}

	@Inject(method = "flipFrame", at = @At(value = "INVOKE", target = SWAP, remap = false))
	private static void damascium$handOver(CallbackInfo ci) {
		FramePacing.handOver();
	}

	@Inject(method = "flipFrame", at = @At(value = "INVOKE", target = SWAP, shift = At.Shift.AFTER, remap = false))
	private static void damascium$catchUp(CallbackInfo ci) {
		FramePacing.catchUp();
	}
}
