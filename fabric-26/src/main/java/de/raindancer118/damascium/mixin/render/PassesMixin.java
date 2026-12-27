package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.PackSections;
import de.raindancer118.damascium.engine.Terrain;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the engine draw the opaque terrain in two steps. */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class PassesMixin {
	@Shadow
	@Final
	private TextureManager textureManager;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	@Final
	private LevelTargetBundle targets;
	@Shadow
	private SkyRenderer skyRenderer;
	@Shadow
	private GpuSampler chunkLayerSampler;
	@Unique
	private boolean damascium$skyIsThere;

	@Shadow
	protected abstract boolean shouldRenderSky();

	/** Before the engine puts its own there. */
	@Inject(method = {"prepareChunkRenders", "prepareChunkRendersIndirect"}, at = @At("HEAD"), cancellable = true, order = 900)
	private void damascium$leaveToPack(CallbackInfoReturnable<ChunkSectionsToRender> result) {
		if (Engine.current() != null && Engine.current().isForPack()) {
			result.setReturnValue(new PackSections());
		}
	}

	/**
	 * The engine wants a look at the depth of what it already knows to be visible, before it draws the rest. That takes a pass of its own.
	 */
	@WrapOperation(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private RenderPass damascium$drawTwice(CommandEncoder encoder, Supplier<String> label, RenderPassLayout layout, GpuTextureView color,
			Optional<Vector4fc> clearColor,
			GpuTextureView depth, OptionalDouble clearDepth, Operation<RenderPass> original,
			@Local(argsOnly = true) ChunkSectionsToRender sections,
			@Local(argsOnly = true) FeatureRenderDispatcher.PreparedFrame features, @Local ChunkSectionsToRender.ImprovedFogTextures fog) {
		damascium$skyIsThere = false;
		if (!(sections instanceof Terrain terrain && terrain.start(levelRenderState.renderWireframeTerrain))) {
			return original.call(encoder, label, layout, color, clearColor, depth, clearDepth);
		}
		Supplier<String> first = () -> "Terrain seen before";
		try (var pass = original.call(encoder, first, layout, color, clearColor, depth, clearDepth)) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("WaterMaskSampler", targets.waterMask.get().getColorTextureView(),
					RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			if (fog == null && shouldRenderSky()) {
				skyRenderer.render(levelRenderState.skyRenderState, pass, levelRenderState.cameraRenderState.fogData.color);
				damascium$skyIsThere = true;
			}
			terrain.renderGroup(ChunkSectionLayerGroup.OPAQUE, pass, chunkLayerSampler, Version.blocks(textureManager), fog,
					levelRenderState.renderWireframeTerrain, features.hasAnyWaterMask());
		}
		terrain.look(depth);
		return original.call(encoder, label, layout, color, Optional.empty(), depth, OptionalDouble.empty());
	}

	@WrapWithCondition(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SkyRenderer;render(Lnet/minecraft/client/renderer/state/level/SkyRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector4f;)V"))
	private boolean damascium$drawsSky(SkyRenderer sky, SkyRenderState state, RenderPass pass, Vector4f fogColor) {
		return !damascium$skyIsThere;
	}
}
