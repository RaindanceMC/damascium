package de.raindancer118.damascium.mixin.models;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the model of a head on the ground or on a wall, which can have an animation as well. */
@Mixin(SkullBlockRenderer.class)
abstract class SkullBlockRendererMixin {
	@Inject(
			method = "renderSkull",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/SkullModelBase;setupAnim(FFF)V", shift = At.Shift.AFTER))
	private static void damascium$move(Direction direction, float yaw, float animation, PoseStack pose, MultiBufferSource buffers,
			int light, SkullModelBase model, RenderType type, CallbackInfo ci) {
		if (PackModels.active) {
			PackModels.move(model, null, animation, 0, 0, yaw, 0);
		}
	}
}
