package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.EarlyParticles;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.LastFog;
import de.raindancer118.damascium.shading.Passes;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.state.ParticlesRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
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
	private ParticlesRenderState particlesRenderState;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	@Final
	private SubmitNodeStorage submitNodeStorage;
	@Shadow
	@Final
	private FeatureRenderDispatcher featureRenderDispatcher;

	/** A pack paints over every pixel of this picture in the end, so nobody sees the color. */
	@WrapOperation(
			method = {"lambda$renderLevel$0", "method_62218"},
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V"))
	private void damascium$clearOnlyDepth(CommandEncoder encoder, GpuTexture picture, int color, GpuTexture depth, double farthest,
			Operation<Void> original) {
		if (Shading.isOn()) {
			encoder.clearDepthTexture(depth, farthest);
		} else {
			original.call(encoder, picture, color, depth, farthest);
		}
	}

	@ModifyArg(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V"))
	private FrameGraphBuilder.Inspector damascium$follow(FrameGraphBuilder.Inspector own, @Local(argsOnly = true) DeltaTracker delta,
			@Local(argsOnly = true) Camera camera, @Local(argsOnly = true, ordinal = 0) Matrix4f view,
			@Local(argsOnly = true, ordinal = 1) Matrix4f projection, @Local(argsOnly = true) Vector4f fog) {
		return !Shading.isOn() ? own
				: new Passes(own, () -> Frame.begin(delta.getGameTimeDeltaPartialTick(true),
						camera, new Matrix4f(view), new Matrix4f(projection), LastFog.known, fog));
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$leave(ClientLevel next, CallbackInfo ci) {
		if (next == null) {
			Frame.worldLeft();
		}
	}

	@Inject(method = {"lambda$addMainPass$1", "method_62214"}, at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=terrain"))
	private void damascium$terrain(CallbackInfo ci) {
		Frame.beforeTerrain();
	}

	/** Those that a pack wants to have before what light shines through. Minecraft has collected them by now. */
	@Inject(
			method = {"lambda$addMainPass$1", "method_62214"},
			at = @At(
					value = "INVOKE_STRING",
					target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
					args = "ldc=submitEntities"))
	private void damascium$earlyParticles(CallbackInfo ci) {
		if (Frame.isDrawing()) {
			EarlyParticles.areDrawn = true;
			particlesRenderState.submit(submitNodeStorage, levelRenderState.cameraRenderState);
			featureRenderDispatcher.renderAllFeatures();
			EarlyParticles.areDrawn = false;
		}
	}

	@Inject(method = "submitEntities", at = @At("HEAD"))
	private void damascium$entities(CallbackInfo ci) {
		Frame.stage(RenderStage.ENTITIES);
	}

	@Inject(method = "submitBlockEntities", at = @At("HEAD"))
	private void damascium$blockEntities(CallbackInfo ci) {
		Frame.stage(RenderStage.BLOCK_ENTITIES);
	}

	@Inject(method = "renderBlockDestroyAnimation", at = @At("HEAD"))
	private void damascium$cracks(CallbackInfo ci) {
		Frame.stage(RenderStage.DESTROY);
	}

	@Inject(method = "renderBlockOutline", at = @At("HEAD"))
	private void damascium$outline(CallbackInfo ci) {
		Frame.noEntity();
		Frame.stage(RenderStage.OUTLINE);
	}

	@Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
	private void damascium$debug(CallbackInfo ci) {
		Frame.noEntity();
		Frame.stage(RenderStage.DEBUG);
	}

	@Inject(
			method = {"lambda$addMainPass$1", "method_62214"},
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=translucent"))
	private void damascium$translucent(CallbackInfo ci) {
		Frame.beforeTranslucent();
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$blockChanged(BlockGetter level, BlockPos pos, BlockState before, BlockState now, int flags, CallbackInfo ci) {
		Frame.blockChanged(pos);
	}

	@Inject(method = "onChunkReadyToRender", at = @At("HEAD"))
	private void damascium$chunkArrived(ChunkPos pos, CallbackInfo ci) {
		Frame.chunkArrived(pos);
	}
}
