package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Beacon beams can be switched off or end at a certain height. */
@Mixin(BeaconRenderer.class)
abstract class BeaconRendererMixin {
	@WrapOperation(
			method = "render(Lnet/minecraft/world/level/block/entity/BeaconBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BeaconRenderer;renderBeaconBeam(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;FJIII)V"))
	private void damascium$beam(PoseStack pose, MultiBufferSource buffers, float partialTick, long time, int from, int height, int color,
			Operation<Void> draw) {
		int most = Settings.get().beaconHeight;
		int left = most == 0 ? height : Math.min(height, most - from);
		if (Settings.get().beaconBeams && left > 0) {
			draw.call(pose, buffers, partialTick, time, from, left, color);
		}
	}
}
