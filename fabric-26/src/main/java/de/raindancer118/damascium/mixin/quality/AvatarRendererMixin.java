package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.helpers.SkinDepth;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link SkinDepth} which models are players, and when their hands are drawn in first person. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin extends LivingEntityRenderer<Avatar, AvatarRenderState, PlayerModel> {
	private AvatarRendererMixin(EntityRendererProvider.Context context, PlayerModel model, float shadow) {
		super(context, model, shadow);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$mark(CallbackInfo ci) {
		((SkinDepth.Skin) getModel()).damascium$setSkin();
	}

	@Inject(method = "submitHand", at = @At("HEAD"))
	private void damascium$deepen(CallbackInfo ci) {
		SkinDepth.prepare(getModel(), 0);
	}
}
