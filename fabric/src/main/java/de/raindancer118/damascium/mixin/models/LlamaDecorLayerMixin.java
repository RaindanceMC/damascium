package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.renderer.entity.layers.LlamaDecorLayer;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the pack go on right after Minecraft has moved the carpet on a llama, which is a model of its own. */
@Mixin(LlamaDecorLayer.class)
abstract class LlamaDecorLayerMixin {
	@ModifyReceiver(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/LlamaModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractChestedHorse;FFFFF)V"))
	private LlamaModel<?> damascium$note(LlamaModel<?> model, AbstractChestedHorse entity, float limbSwing, float limbSpeed, float age,
			float headYaw, float headPitch) {
		PackModels.note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		return model;
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/LlamaModel;setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractChestedHorse;FFFFF)V",
					shift = At.Shift.AFTER))
	private void damascium$move(CallbackInfo ci) {
		PackModels.moveNoted();
	}
}
