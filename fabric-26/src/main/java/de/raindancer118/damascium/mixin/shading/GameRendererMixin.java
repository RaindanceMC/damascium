package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecraft shakes the projection when the player walks. Packs calculate with it, so with them the camera shakes instead, like in Iris
 * (MixinModelViewBobbing, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@WrapWithCondition(
			method = "render",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
	private boolean damascium$waitForPack(GameRenderer renderer) {
		// The preview is told on its own
		return Preview.isDrawing() || ShaderOverlay.isWorldShown();
	}

	/** Packs mix what is translucent themselves, in the order in which it is drawn. */
	@ModifyReturnValue(method = "useImprovedTransparency", at = @At("RETURN"))
	private boolean damascium$mixInOrder(boolean isImproved) {
		return isImproved && !Shading.isOn();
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
	private float damascium$keepSteady(float spinning, @Local PlayerRenderState player, @Share("view") LocalRef<Matrix4f> view) {
		if (view.get() == null) {
			return spinning;
		}
		float scale = ((GameRenderer) (Object) this).gameRenderState().optionsRenderState.screenEffectScale;
		float strength = spinning * scale * scale;
		if (strength > 0) {
			// Like Minecraft does it with the projection
			float narrow = 5 / (strength * strength + 5) - strength * 0.04F;
			var axis = new Vector3f(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2);
			float angle = player.spinningEffectAngle * Mth.DEG_TO_RAD;
			view.get().rotate(angle, axis).scale(1 / (narrow * narrow), 1, 1).rotate(-angle, axis);
		}
		return 0;
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
	private void damascium$shakeCamera(LevelRenderer world, GraphicsResourceAllocator memory, boolean hasOutline, CameraRenderState camera,
			GpuBufferSlice fog, boolean isDepthWanted, Operation<Void> original,
			@Share("view") LocalRef<Matrix4f> view) {
		var steady = camera.viewRotationMatrix;
		if (view.get() != null) {
			camera.viewRotationMatrix = view.get().mul(steady);
		}
		try {
			original.call(world, memory, hasOutline, camera, fog, isDepthWanted);
		} finally {
			camera.viewRotationMatrix = steady;
		}
	}

	@WrapWithCondition(
			method = "renderItemInHand",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V"))
	private boolean damascium$handIsThere(FirstPersonHandsAndItemsRenderer hands, float partialTick, PoseStack pose, SubmitNodeCollector to,
			PlayerRenderState player, FirstPersonHandsAndItemsRenderState state) {
		return !Shading.isOn();
	}
}
