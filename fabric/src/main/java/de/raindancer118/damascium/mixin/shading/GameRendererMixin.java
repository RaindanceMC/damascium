package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ShaderOverlay;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft shakes the projection when the player walks. Packs calculate with it, so with them the camera shakes instead, like in Iris
 * (MixinModelViewBobbing, LGPL-3.0, https://github.com/IrisShaders/Iris).
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** How many blocks behind the terrain things still have to be seen with a pack. */
	private static final float BEHIND_TERRAIN = 1024;
	@Shadow
	@Final
	Minecraft minecraft;
	@Shadow
	@Final
	private Camera mainCamera;
	@Shadow
	private int confusionAnimationTick;

	@Shadow
	public abstract void bobHurt(PoseStack pose, float partialTick);

	@Shadow
	public abstract void bobView(PoseStack pose, float partialTick);

	@Inject(method = "reloadShaders", at = @At("HEAD"))
	private void damascium$forget(ResourceProvider resources, CallbackInfo ci) {
		Shading.forget();
	}

	@WrapWithCondition(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private boolean damascium$waitForPack(GameRenderer renderer, DeltaTracker delta) {
		return ShaderOverlay.isWorldShown();
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;",
					ordinal = 0,
					remap = false))
	private Matrix4f damascium$keepProjection(Matrix4f projection, Matrix4fc bobbing, Operation<Matrix4f> original) {
		return Shading.isOn() ? projection : original.call(projection, bobbing);
	}

	@ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
	private float damascium$keepSteady(float spinning, @Share("spinning") LocalFloatRef kept) {
		kept.set(spinning);
		return Shading.isOn() ? 0 : spinning;
	}

	@WrapOperation(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;", remap = false))
	private Matrix4f damascium$shakeCamera(Matrix4f view, Quaternionfc rotation, Operation<Matrix4f> original, DeltaTracker delta,
			@Share("spinning") LocalFloatRef kept) {
		if (!Shading.isOn()) {
			return original.call(view, rotation);
		}
		var pose = new PoseStack();
		bobHurt(pose, mainCamera.getPartialTickTime());
		if (minecraft.options.bobView().get()) {
			bobView(pose, mainCamera.getPartialTickTime());
		}
		view.set(pose.last().pose());
		float scale = minecraft.options.screenEffectScale().get().floatValue();
		float strength = kept.get() * scale * scale;
		if (strength > 0) {
			// Like Minecraft does it with the projection
			float narrow = 5 / (strength * strength + 5) - strength * 0.04F;
			var axis = new Vector3f(0, Mth.SQRT_OF_TWO / 2, Mth.SQRT_OF_TWO / 2);
			float angle = (confusionAnimationTick + delta.getGameTimeDeltaPartialTick(true))
					* (minecraft.player.hasEffect(MobEffects.CONFUSION) ? 7 : 20) * Mth.DEG_TO_RAD;
			view.rotate(angle, axis).scale(1 / (narrow * narrow), 1, 1).rotate(-angle, axis);
		}
		return view.rotate(rotation);
	}

	@Inject(method = "getDepthFar", at = @At("HEAD"), cancellable = true)
	private void damascium$far(CallbackInfoReturnable<Float> result) {
		if (Shading.isOn()) {
			result.setReturnValue(Math.max(((GameRenderer) (Object) this).getRenderDistance() + BEHIND_TERRAIN, Shading.endOfDepth()));
		}
	}

	@WrapWithCondition(
			method = "renderItemInHand",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;"
							+ "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
	private boolean damascium$handIsThere(ItemInHandRenderer hands, float partialTick, PoseStack pose,
			MultiBufferSource.BufferSource buffers, LocalPlayer player, int light) {
		return !Shading.isOn();
	}
}
