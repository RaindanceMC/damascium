package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack which part of the sky Minecraft draws, and tilts the path of the sun the way packs want it. */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
	@Inject(method = "renderSkyDisc", at = @At("HEAD"))
	private void damascium$sky(CallbackInfo ci) {
		Frame.stage(RenderStage.SKY);
	}

	@Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
	private void damascium$sunset(CallbackInfo ci) {
		Frame.stage(RenderStage.SUNSET);
		if (Frame.isInFluid()) {
			ci.cancel();
		}
	}

	@Inject(
			method = "renderSunMoonAndStars",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V",
					ordinal = 0,
					shift = At.Shift.AFTER))
	private void damascium$tilt(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
		float angle = Frame.sunPathRotation();
		if (angle != 0) {
			pose.rotateDegrees(Axis.ZP, angle);
		}
	}

	@Inject(method = "renderSun", at = @At("HEAD"))
	private void damascium$sun(CallbackInfo ci) {
		Frame.stage(RenderStage.SUN);
	}

	@Inject(method = "renderMoon", at = @At("HEAD"))
	private void damascium$moon(CallbackInfo ci) {
		Frame.stage(RenderStage.MOON);
	}

	@Inject(method = "renderStars", at = @At("HEAD"))
	private void damascium$stars(CallbackInfo ci) {
		Frame.stage(RenderStage.STARS);
	}

	/** It hides the lower half of the sky behind the color of the fog. Packs do that themselves, if they want it. */
	@Inject(method = "renderSkyOccluder", at = @At("HEAD"), cancellable = true)
	private void damascium$belowTheHorizon(CallbackInfo ci) {
		if (Frame.isDrawing()) {
			ci.cancel();
		}
	}
}
