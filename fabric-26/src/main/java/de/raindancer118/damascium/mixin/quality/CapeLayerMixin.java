package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.helpers.Capes;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hangs capes of cloth on players instead of those of Minecraft, see {@link Capes}. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin extends RenderLayer<AvatarRenderState, PlayerModel> {
	CapeLayerMixin(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
		super(renderer);
	}

	@Inject(
			method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I"
					+ "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"),
			cancellable = true)
	private void damascium$submit(PoseStack pose, SubmitNodeCollector to, int light, AvatarRenderState state, float yaw, float pitch,
			CallbackInfo ci) {
		if (Capes.submit(state, getParentModel(), pose, to, light)) {
			ci.cancel();
		}
	}
}
