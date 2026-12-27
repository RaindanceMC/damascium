package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.Subject;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Parrots that sit there are no entities, so the player remembers for them. */
@Mixin(ParrotOnShoulderLayer.class)
abstract class ParrotOnShoulderLayerMixin {
	@ModifyArg(
			method = "submitOnShoulder",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/resources/Identifier;III)V"))
	private Object damascium$tell(Object parrot, @Local(argsOnly = true) AvatarRenderState player) {
		((Subject) parrot).damascium$setEntity(((Subject) player).damascium$entity());
		return parrot;
	}
}
