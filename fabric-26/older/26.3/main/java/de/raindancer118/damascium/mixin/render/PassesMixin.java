package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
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
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
	private GpuSampler chunkLayerSampler;

	/** Before the engine puts its own there. */
	@Inject(method = {"prepareChunkRenders", "prepareChunkRendersIndirect"}, at = @At("HEAD"), cancellable = true, order = 900)
	private void damascium$leaveToPack(CallbackInfoReturnable<ChunkSectionsToRender> result) {
		if (Engine.current() != null && Engine.current().isForPack()) {
			result.setReturnValue(new PackSections());
		}
	}

	/**
	 * The engine wants a look at the depth of what it already knows to be visible, before it draws the rest. The sky is there by now,
	 * Minecraft draws it first.
	 */
	@WrapOperation(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private RenderPass damascium$drawTwice(CommandEncoder encoder, Supplier<String> label, GpuTextureView color,
			Optional<Vector4fc> clearColor, GpuTextureView depth,
			OptionalDouble clearDepth, Operation<RenderPass> original, @Local(argsOnly = true) ChunkSectionsToRender sections) {
		if (sections instanceof Terrain terrain && terrain.start(levelRenderState.renderWireframeTerrain)) {
			Supplier<String> first = () -> "Terrain seen before";
			try (var pass = original.call(encoder, first, color, clearColor, depth, clearDepth)) {
				RenderSystem.bindDefaultUniforms(pass);
				terrain.renderGroup(ChunkSectionLayerGroup.OPAQUE, pass, chunkLayerSampler, Version.blocks(textureManager),
						levelRenderState.renderWireframeTerrain);
			}
			terrain.look(depth);
		}
		return original.call(encoder, label, color, clearColor, depth, clearDepth);
	}
}
