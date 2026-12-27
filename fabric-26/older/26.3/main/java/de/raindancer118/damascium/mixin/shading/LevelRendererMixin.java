package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTexture;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Passes;
import de.raindancer118.damascium.shading.Shading;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack where in the picture Minecraft is. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** Minecraft tells its profiler what comes next. */
	private static final String NEXT_PART = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V";

	@Shadow
	@Final
	private LevelRenderState levelRenderState;

	/** A pack paints over every pixel of this picture in the end, so nobody sees the color. */
	@WrapOperation(
			method = "lambda$render$0",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lorg/joml/Vector4fc;Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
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
	private FrameGraphBuilder.Inspector damascium$follow(FrameGraphBuilder.Inspector own,
			@Local(argsOnly = true) CameraRenderState camera) {
		return !Shading.isOn() ? own
				: new Passes(own, () -> Frame.begin(levelRenderState.worldPartialTicks,
						new Matrix4f(camera.viewRotationMatrix), new Matrix4f(camera.projectionMatrix), camera.fogData,
						camera.fogData.color));
	}

	/** Right before Minecraft opens the pass that nearly everything is drawn in. */
	@Inject(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;prepareTranslucents()V",
					shift = At.Shift.AFTER))
	private void damascium$terrain(CallbackInfo ci) {
		Frame.beforeTerrain();
	}

	/** The pack has something to do between what is solid and what is not, and only without an open pass. */
	@Inject(
			method = "executeClassicTransparency",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=translucentTerrain"))
	private void damascium$translucent(CallbackInfo ci, @Local(argsOnly = true) LocalRef<RenderPass> pass,
			@Share("second") LocalRef<RenderPass> second) {
		if (!Frame.isDrawing()) {
			return;
		}
		pass.get().close();
		Frame.beforeTranslucent();
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		second.set(RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Translucent", target.getColorTextureView(),
				Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()));
		RenderSystem.bindDefaultUniforms(second.get());
		pass.set(second.get());
	}

	/** Minecraft only knows the first one. */
	@Inject(method = "executeClassicTransparency", at = @At("RETURN"))
	private void damascium$close(CallbackInfo ci, @Share("second") LocalRef<RenderPass> second) {
		if (second.get() != null) {
			second.get().close();
		}
	}

	/** What comes next is on top of the finished picture. */
	@Inject(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOutline(Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V"))
	private void damascium$end(CallbackInfo ci) {
		Frame.end();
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
}
