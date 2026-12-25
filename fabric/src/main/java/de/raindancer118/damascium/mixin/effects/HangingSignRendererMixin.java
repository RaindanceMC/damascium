package de.raindancer118.damascium.mixin.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.effects.Sway;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets signs swing around the points they hang on. */
@Mixin(HangingSignRenderer.class)
abstract class HangingSignRendererMixin {
	/** From the middle of the model to where the chains begin. */
	@Unique
	private static final float damascium$CHAINS = 0.375F;
	/** Of the one that is being drawn, in degrees. */
	@Unique
	private float damascium$angle;

	@Inject(
			method = "render(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At("HEAD"))
	private void damascium$look(SignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
			CallbackInfo ci) {
		damascium$angle = Sway.angle(sign, partialTick);
	}

	@Inject(method = "translateSign", at = @At("TAIL"))
	private void damascium$swing(PoseStack pose, float yaw, BlockState state, CallbackInfo ci) {
		if (damascium$angle != 0) {
			pose.translate(0, damascium$CHAINS, 0);
			pose.mulPose(Axis.XP.rotationDegrees(damascium$angle));
			pose.translate(0, -damascium$CHAINS, 0);
		}
	}
}
