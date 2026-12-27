package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.PackModels;
import de.raindancer118.damascium.models.Subject;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells which entity is going to be drawn, moves the end of its leash, and changes the size and the strength of its shadow. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@Shadow
	protected float shadowRadius;

	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
			at = @At("HEAD"))
	private void damascium$tell(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
		if (PackModels.active) {
			((Subject) state).damascium$setEntity(entity);
		}
	}

	/** The leash is tied to where the pack has the neck. */
	@ModifyExpressionValue(
			method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Leashable;getLeashOffset(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$tie(Vec3 usual, @Local(argsOnly = true) EntityRenderState state) {
		return PackModels.leash(state, usual);
	}

	@ModifyExpressionValue(
			method = "extractShadow",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;getShadowRadius(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F"))
	private float damascium$size(float usual, @Local(argsOnly = true) EntityRenderState state) {
		return PackModels.shadowSize(state, usual, shadowRadius);
	}

	@ModifyExpressionValue(
			method = "extractShadow",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;getShadowStrength(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)F"))
	private float damascium$opacity(float usual, @Local(argsOnly = true) EntityRenderState state) {
		return PackModels.shadowOpacity(state, usual);
	}
}
