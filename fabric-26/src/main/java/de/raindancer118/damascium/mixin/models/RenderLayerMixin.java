package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Gives clothes that are a model of their own, like those of a drowned or a stray, the texture that the pack wants. */
@Mixin(RenderLayer.class)
abstract class RenderLayerMixin {
	@ModifyArg(
			method = "coloredCutoutModelCopyLayerRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/Model;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;II)V"))
	private static Identifier damascium$texture(Identifier usual, @Local(argsOnly = true) Model<?> model,
			@Local(argsOnly = true) LivingEntityRenderState state) {
		return PackModels.texture(model, state, usual);
	}
}
