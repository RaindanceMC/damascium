package de.raindancer118.damascium.mixin.quality;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.helpers.Capes;
import net.minecraft.client.model.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Capes can be cloth, see {@link Capes}. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
	@Inject(method = "renderCloak", at = @At("HEAD"), cancellable = true)
	private void damascium$bend(PoseStack pose, VertexConsumer to, int light, int overlay, CallbackInfo ci) {
		if (Capes.draw((PlayerModel<?>) (Object) this, pose, to, light, overlay)) {
			ci.cancel();
		}
	}
}
