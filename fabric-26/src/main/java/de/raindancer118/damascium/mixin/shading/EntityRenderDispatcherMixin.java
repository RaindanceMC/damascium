package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Numbered;
import de.raindancer118.damascium.shading.Shading;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which entity it draws. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@ModifyReturnValue(method = "extractEntity", at = @At("RETURN"))
	private EntityRenderState damascium$number(EntityRenderState state, @Local(argsOnly = true) Entity entity) {
		if (Shading.isOn()) {
			((Numbered) state).damascium$number(Frame.idOf(entity));
		}
		return state;
	}

	@Inject(method = "submit", at = @At("HEAD"))
	private void damascium$enter(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack pose,
			SubmitNodeCollector to, CallbackInfo ci) {
		Frame.entity(((Numbered) state).damascium$number());
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private void damascium$leave(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack pose,
			SubmitNodeCollector to, CallbackInfo ci) {
		Frame.noEntity();
	}

	@WrapOperation(
			method = "submit",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitShadow(Lcom/mojang/blaze3d/vertex/PoseStack;FLjava/util/List;)V"))
	private void damascium$shadow(SubmitNodeCollector to, PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces,
			Operation<Void> original) {
		if (!Frame.hasShadows()) {
			int before = Frame.entity("minecraft:entity_shadow");
			original.call(to, pose, radius, pieces);
			Frame.restore(before);
		}
	}

	@WrapOperation(
			method = "submit",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitFlame(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lorg/joml/Quaternionf;)V"))
	private void damascium$flame(SubmitNodeCollector to, PoseStack pose, EntityRenderState state, Quaternionf rotation,
			Operation<Void> original) {
		int before = Frame.entity("minecraft:entity_flame");
		original.call(to, pose, state, rotation);
		Frame.restore(before);
	}
}
