package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecraft always resizes its effects to the window, so they ignore the size they get and look at the window instead. The outline of
 * glowing mobs has the size of the world here, and would shrink into a corner.
 */
@Mixin(PostChain.class)
abstract class PostChainMixin {
	@Shadow
	private int screenWidth;
	@Shadow
	private int screenHeight;

	@ModifyExpressionValue(method = "resize", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;width:I"))
	private int damascium$wantedWidth(int window, int width, int height) {
		return width;
	}

	@ModifyExpressionValue(method = "resize", at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;height:I"))
	private int damascium$wantedHeight(int window, int width, int height) {
		return height;
	}

	@ModifyExpressionValue(
			method = "updateOrthoMatrix",
			at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;width:I"))
	private int damascium$width(int window) {
		return screenWidth;
	}

	@ModifyExpressionValue(
			method = "updateOrthoMatrix",
			at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;height:I"))
	private int damascium$height(int window) {
		return screenHeight;
	}
}
