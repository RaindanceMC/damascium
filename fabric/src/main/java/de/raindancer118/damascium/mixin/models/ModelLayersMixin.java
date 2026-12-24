package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.layers.EnergySwirlLayer;
import net.minecraft.client.renderer.entity.layers.SaddleLayer;
import net.minecraft.client.renderer.entity.layers.SlimeOuterLayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Some layers have a model of their own: the saddle of pigs and striders, the outer shell of a slime, the blue swirls around a charged
 * creeper or a wither. Lets the pack go on right after Minecraft has moved it.
 */
@Mixin({SaddleLayer.class, SlimeOuterLayer.class, EnergySwirlLayer.class})
abstract class ModelLayersMixin {
	@ModifyReceiver(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
	private EntityModel<?> damascium$note(EntityModel<?> model, Entity entity, float limbSwing, float limbSpeed, float age, float headYaw,
			float headPitch) {
		PackModels.note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		return model;
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
					shift = At.Shift.AFTER))
	private void damascium$move(CallbackInfo ci) {
		PackModels.moveNoted();
	}
}
