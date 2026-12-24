package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Moves the end of the leash that is at the entity. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	/** The leash is tied to where the pack has the neck. */
	@ModifyExpressionValue(
			method = "renderLeash",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getLeashOffset(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 damascium$tie(Vec3 usual) {
		return PackModels.leash(usual);
	}
}
