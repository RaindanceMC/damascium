package de.raindancer118.damascium.mixin.card;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import de.raindancer118.damascium.card.LateTarget;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The depth of the hand while an effect lies over the whole picture. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "NEW",
					target = "(Ljava/lang/String;IILcom/mojang/renderpearl/api/GpuFormat;Lcom/mojang/renderpearl/api/GpuFormat;)Lcom/mojang/blaze3d/pipeline/TextureTarget;"))
	private TextureTarget damascium$later(String label, int width, int height, GpuFormat color, GpuFormat depth,
			Operation<TextureTarget> original) {
		return new LateTarget(label, width, height, color, depth);
	}
}
