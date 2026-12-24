package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the pack go on right after Minecraft has moved the armor of a horse, which is a model of its own. */
@Mixin(HorseArmorLayer.class)
abstract class HorseArmorLayerMixin {
	@ModifyReceiver(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/HorseModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;FFFFF)V"))
	private HorseModel<?> damascium$note(HorseModel<?> model, AbstractHorse entity, float limbSwing, float limbSpeed, float age,
			float headYaw, float headPitch) {
		PackModels.note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		return model;
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/HorseModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;FFFFF)V",
					shift = At.Shift.AFTER))
	private void damascium$move(CallbackInfo ci) {
		PackModels.moveNoted();
	}
}
