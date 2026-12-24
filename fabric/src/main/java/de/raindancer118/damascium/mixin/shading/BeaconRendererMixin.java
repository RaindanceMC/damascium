package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Light throws no shadow. */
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
}
