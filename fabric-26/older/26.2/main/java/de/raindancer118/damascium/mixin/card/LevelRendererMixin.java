package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.TextureTarget;
import de.raindancer118.damascium.card.LateTarget;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The outline of glowing mobs. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "NEW",
					target = "(Ljava/lang/String;IIZLcom/mojang/blaze3d/GpuFormat;)Lcom/mojang/blaze3d/pipeline/TextureTarget;"))
	private TextureTarget damascium$later(String label, int width, int height, boolean useDepth, GpuFormat color,
			Operation<TextureTarget> original) {
		return new LateTarget(label, width, height, useDepth, color);
	}
}
