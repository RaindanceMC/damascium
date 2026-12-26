package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.DeepBeam;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Light throws no shadow, but may have a depth. */
@Mixin(BeaconRenderer.class)
abstract class BeaconRendererMixin {
	@Inject(
			method = "render(Lnet/minecraft/world/level/block/entity/BeaconBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"),
			cancellable = true)
	private void damascium$noBeam(BeaconBlockEntity beacon, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
			int overlay, CallbackInfo ci) {
		if (Frame.isShadow()) {
			ci.cancel();
		}
	}

	@ModifyExpressionValue(
			method = "renderBeaconBeam(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/resources/ResourceLocation;FFJIIIFF)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/RenderType;beaconBeam(Lnet/minecraft/resources/ResourceLocation;Z)Lnet/minecraft/client/renderer/RenderType;"))
	private static RenderType damascium$depth(RenderType usual) {
		return DeepBeam.of(usual);
	}
}
