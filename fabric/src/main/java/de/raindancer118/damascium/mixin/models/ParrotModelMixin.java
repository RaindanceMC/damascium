package de.raindancer118.damascium.mixin.models;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.ParrotModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the pack move a parrot on a shoulder. That is no entity of its own, so Minecraft moves its model in another way. */
@Mixin(ParrotModel.class)
abstract class ParrotModelMixin {
	@Inject(
			method = "renderOnShoulder",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/ParrotModel;setupAnim(Lnet/minecraft/client/model/ParrotModel$State;IFFFFF)V",
					shift = At.Shift.AFTER))
	private void damascium$move(PoseStack pose, VertexConsumer to, int light, int overlay, float limbSwing, float limbSpeed, float headYaw,
			float headPitch, int age, CallbackInfo ci) {
		PackModels.moveOnShoulder((ParrotModel) (Object) this, limbSwing, limbSpeed, age, headYaw, headPitch);
	}
}
