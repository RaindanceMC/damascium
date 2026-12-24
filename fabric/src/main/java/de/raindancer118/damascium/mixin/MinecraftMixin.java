package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.engine.WindowCopy;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Copies the finished picture into the window instead of drawing it there, and leaves out clearing a window that the copy covers
 * completely.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@WrapWithCondition(
			method = "runTick",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", ordinal = 0))
	private boolean damascium$keepWindow(int what, boolean checkError) {
		return !WindowCopy.isCovered();
	}

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen(II)V"))
	private void damascium$copyToWindow(RenderTarget picture, int width, int height, Operation<Void> draw) {
		if (!WindowCopy.show(picture, width, height)) {
			draw.call(picture, width, height);
		}
	}
}
