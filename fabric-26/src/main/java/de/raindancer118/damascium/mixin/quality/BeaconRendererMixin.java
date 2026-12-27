package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Beacon beams can be switched off or end at a certain height. */
@Mixin(BeaconRenderer.class)
abstract class BeaconRendererMixin {
	@WrapOperation(
			method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BeaconRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/blockentity/BeaconRenderer;submitBeaconBeam(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;FFIII)V"))
	private void damascium$beam(PoseStack pose, SubmitNodeCollector collector, float radius, float time, int from, int height, int color,
			Operation<Void> submit) {
		int most = Settings.get().beaconHeight;
		int left = most == 0 ? height : Math.min(height, most - from);
		if (Settings.get().beaconBeams && left > 0) {
			submit.call(pose, collector, radius, time, from, left, color);
		}
	}
}
