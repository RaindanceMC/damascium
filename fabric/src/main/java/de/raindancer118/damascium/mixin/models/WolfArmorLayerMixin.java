package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.renderer.entity.layers.WolfArmorLayer;
import net.minecraft.world.entity.animal.Wolf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the pack go on right after Minecraft has moved the armor of a wolf, which is a model of its own. */
@Mixin(WolfArmorLayer.class)
abstract class WolfArmorLayerMixin {
	@ModifyReceiver(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/WolfModel;setupAnim(Lnet/minecraft/world/entity/animal/Wolf;FFFFF)V"))
	private WolfModel<?> damascium$note(WolfModel<?> model, Wolf entity, float limbSwing, float limbSpeed, float age, float headYaw,
			float headPitch) {
		PackModels.note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		return model;
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/WolfModel;setupAnim(Lnet/minecraft/world/entity/animal/Wolf;FFFFF)V",
					shift = At.Shift.AFTER))
	private void damascium$move(CallbackInfo ci) {
		PackModels.moveNoted();
	}
}
