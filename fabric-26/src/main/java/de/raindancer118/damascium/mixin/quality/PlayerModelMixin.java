package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.helpers.SkinDepth;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players can have {@link SkinDepth}. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin implements SkinDepth.Skin {
	@Unique
	private boolean damascium$isSkin;

	@Override
	public void damascium$setSkin() {
		damascium$isSkin = true;
	}

	@Override
	public boolean damascium$isSkin() {
		return damascium$isSkin;
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
	private void damascium$deepen(AvatarRenderState state, CallbackInfo ci) {
		SkinDepth.prepare((PlayerModel) (Object) this, state.distanceToCameraSq);
	}
}
