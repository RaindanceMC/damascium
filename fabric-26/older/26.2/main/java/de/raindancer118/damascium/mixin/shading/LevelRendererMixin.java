package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Passes;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack where in the picture Minecraft is. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** Minecraft tells its profiler what comes next. */
	private static final String NEXT_PART = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V";

	/** A pack paints over every pixel of this picture in the end, so nobody sees the color. */
	@WrapOperation(
			method = "lambda$render$0",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
	private void damascium$clearOnlyDepth(CommandEncoder encoder, GpuTexture picture, Vector4fc color, GpuTexture depth, double farthest,
			Operation<Void> original) {
		if (Shading.isOn()) {
			encoder.clearDepthTexture(depth, farthest);
		} else {
			original.call(encoder, picture, color, depth, farthest);
		}
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$open(CallbackInfo ci) {
		if (Shading.isOn()) {
			Frame.open(Minecraft.getInstance().gameRenderer.mainCamera());
		}
	}

	@ModifyArg(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V"))
	private FrameGraphBuilder.Inspector damascium$follow(FrameGraphBuilder.Inspector own, @Local(argsOnly = true) DeltaTracker delta,
			@Local(argsOnly = true) CameraRenderState camera, @Local(argsOnly = true) Matrix4fc view) {
		return !Shading.isOn() ? own
				: new Passes(own, () -> Frame.begin(delta.getGameTimeDeltaPartialTick(true), new Matrix4f(view),
						new Matrix4f(camera.projectionMatrix), camera.fogData, camera.fogData.color));
	}

	/** What is on top of everything, and with that the end, is only there if there is something. */
	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V",
					shift = At.Shift.AFTER))
	private void damascium$end(CallbackInfo ci) {
		Frame.end();
	}

	@Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=solidTerrain"))
	private void damascium$terrain(CallbackInfo ci) {
		Frame.beforeTerrain();
	}

	@Inject(method = "submitEntities", at = @At("HEAD"))
	private void damascium$entities(CallbackInfo ci) {
		Frame.stage(RenderStage.ENTITIES);
	}

	@Inject(method = "submitBlockEntities", at = @At("HEAD"))
	private void damascium$blockEntities(CallbackInfo ci) {
		Frame.stage(RenderStage.BLOCK_ENTITIES);
	}

	@Inject(method = "submitBlockDestroyAnimation", at = @At("HEAD"))
	private void damascium$cracks(CallbackInfo ci) {
		Frame.stage(RenderStage.DESTROY);
	}

	@Inject(method = "submitBlockOutline", at = @At("HEAD"))
	private void damascium$outline(CallbackInfo ci) {
		Frame.noEntity();
		Frame.stage(RenderStage.OUTLINE);
	}

	@Inject(
			method = "submitFeatures",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/state/level/ParticlesRenderState;submit(Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
	private void damascium$particles(CallbackInfo ci) {
		Frame.noEntity();
		Frame.stage(RenderStage.PARTICLES);
	}

	@Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=translucentTerrain"))
	private void damascium$translucent(CallbackInfo ci) {
		Frame.beforeTranslucent();
	}
}
