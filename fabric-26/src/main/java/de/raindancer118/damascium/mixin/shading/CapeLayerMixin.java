package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cape is no item, but packs can give it a number like one. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
	private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V";

	@Inject(method = SUBMIT, at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci) {
		Frame.wear("minecraft:player_cape");
	}

	@Inject(method = SUBMIT, at = @At("RETURN"))
	private void damascium$end(CallbackInfo ci) {
		Frame.noItem();
	}
}
