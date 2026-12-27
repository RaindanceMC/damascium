package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Minecraft shakes the projection when the player walks. Packs calculate with it, so with them the camera shakes instead, like in Iris
 * (MixinModelViewBobbing, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Shadow
	private float spinningEffectTime;
	@Shadow
	private float spinningEffectSpeed;

	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean damascium$waitForPack(GameRenderer renderer, DeltaTracker delta) {
		// The preview is told on its own
		return Preview.isDrawing() || ShaderOverlay.isWorldShown();
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;", ordinal = 0))
	private Matrix4f damascium$keepProjection(Matrix4f projection, Matrix4fc bobbing, Operation<Matrix4f> original,
			@Share("view") LocalRef<Matrix4f> view) {
		if (!Shading.isOn()) {
			return original.call(projection, bobbing);
		}
		view.set(new Matrix4f(bobbing));
		return projection;
	}

	@ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F", ordinal = 0))
	private float damascium$keepSteady(float spinning, @Local(argsOnly = true) DeltaTracker delta, @Share("view") LocalRef<Matrix4f> view) {
		if (view.get() == null) {
			return spinning;
		}
		float scale = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
		float strength = spinning * scale * scale;
		if (strength > 0) {
			// Like Minecraft does it with the projection
			float narrow = 5 / (strength * strength + 5) - strength * 0.04F;
			var axis = new Vector3f(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2);
			float angle = (spinningEffectTime + delta.getGameTimeDeltaPartialTick(false) * spinningEffectSpeed) * Mth.DEG_TO_RAD;
			view.get().rotate(angle, axis).scale(1 / (narrow * narrow), 1, 1).rotate(-angle, axis);
		}
		return 0;
	}

	@ModifyArg(
			method = "renderLevel",
			index = 4,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
	private Matrix4f damascium$shakeCamera(Matrix4f rotation, @Share("view") LocalRef<Matrix4f> view) {
		return view.get() == null ? rotation : view.get().mul(rotation);
	}

	/** Packs know where depth ends, or everything far away has to be in it as well. */
	@ModifyReturnValue(method = "getDepthFar", at = @At("RETURN"))
	private float damascium$far(float far) {
		float end = Shading.endOfDepth();
		return end > 0 ? end : far;
	}

	@WrapWithCondition(
			method = "renderItemInHand",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V"))
	private boolean damascium$handIsThere(ItemInHandRenderer hands, float partialTick, PoseStack pose, SubmitNodeCollector to,
			LocalPlayer player, int light) {
		return !Shading.isOn();
	}
}
