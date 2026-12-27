package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Shading;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack where in the picture Minecraft is. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** Minecraft tells its profiler what comes next. */
	private static final String NEXT_PART = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V";

	private static final String MAIN_PASS = "lambda$addMainPass$0";
	private static final Supplier<String> SKY = () -> "Sky";

	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	@Final
	private OptionsRenderState optionsRenderState;
	@Shadow
	private SkyRenderer skyRenderer;

	@Shadow
	protected abstract boolean shouldRenderSky();

	@Inject(method = "render", at = @At("HEAD"))
	private void damascium$open(CallbackInfo ci) {
		if (Shading.isOn()) {
			// Packs make their own
			optionsRenderState.improvedFog = false;
			Frame.open(Minecraft.getInstance().gameRenderer.mainCamera());
		}
	}

	/** Without a pack the pass that nearly everything is drawn in wipes the old picture away. A pack paints over all of it in the end. */
	@Inject(method = MAIN_PASS, at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci) {
		if (!Frame.isDrawing()) {
			return;
		}
		var camera = levelRenderState.cameraRenderState;
		Frame.begin(levelRenderState.worldPartialTicks, new Matrix4f(camera.viewRotationMatrix), new Matrix4f(camera.projectionMatrix),
				camera.fogData, camera.fogData.color);
		Frame.stage(RenderStage.CUSTOM_SKY);
	}

	/** Between the sky and the terrain the pack has something to do, and only without an open pass. */
	@WrapOperation(
			method = MAIN_PASS,
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private RenderPass damascium$skyFirst(CommandEncoder encoder, Supplier<String> label, RenderPassLayout layout, GpuTextureView color,
			Optional<Vector4fc> clearColor, GpuTextureView depth, OptionalDouble clearDepth, Operation<RenderPass> original) {
		if (!Frame.isDrawing()) {
			return original.call(encoder, label, layout, color, clearColor, depth, clearDepth);
		}
		if (shouldRenderSky()) {
			try (var pass = original.call(encoder, SKY, layout, color, Optional.empty(), depth, OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				skyRenderer.render(levelRenderState.skyRenderState, pass, levelRenderState.cameraRenderState.fogData.color);
			}
		}
		Frame.noEntity();
		Frame.beforeTerrain();
		return original.call(encoder, label, layout, color, Optional.empty(), depth, OptionalDouble.empty());
	}

	@WrapWithCondition(
			method = MAIN_PASS,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SkyRenderer;render(Lnet/minecraft/client/renderer/state/level/SkyRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector4f;)V"))
	private boolean damascium$drawsSky(SkyRenderer sky, SkyRenderState state, RenderPass pass, Vector4f fogColor) {
		return !Frame.isDrawing();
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
		second.set(RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Translucent",
				RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(),
				OptionalDouble.empty()));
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
			method = MAIN_PASS,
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
