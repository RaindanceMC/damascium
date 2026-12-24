package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which entity it draws. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$enter(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, CallbackInfo ci) {
		Frame.entity(entity);
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void damascium$leave(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
			MultiBufferSource buffers, int light, CallbackInfo ci) {
		Frame.noEntity();
	}

	@WrapMethod(method = "renderShadow")
	private static void damascium$shadow(PoseStack pose, MultiBufferSource buffers, Entity entity, float strength, float partialTick,
			LevelReader level, float radius, Operation<Void> original) {
		if (!Frame.hasShadows()) {
			int before = Frame.entity("minecraft:entity_shadow");
			original.call(pose, buffers, entity, strength, partialTick, level, radius);
			Frame.restore(before);
		}
	}

	@WrapMethod(method = "renderFlame")
	private void damascium$flame(PoseStack pose, MultiBufferSource buffers, Entity entity, Quaternionf rotation, Operation<Void> original) {
		int before = Frame.entity("minecraft:entity_flame");
		original.call(pose, buffers, entity, rotation);
		Frame.restore(before);
	}
}
