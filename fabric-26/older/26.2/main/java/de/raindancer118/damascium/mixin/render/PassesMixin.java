package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuSampler;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.PackTerrain;
import de.raindancer118.damascium.engine.Terrain;
import de.raindancer118.damascium.horizon.GameAround;
import java.util.EnumMap;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft opens a pass per group of layers here, and what it draws in there is a record. So the engine takes the place of the whole pass.
 */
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
	private GameRenderer gameRenderer;
	@Unique
	private Terrain damascium$terrain;

	@Inject(method = "prepareChunkRenders", at = @At("HEAD"), cancellable = true)
	private void damascium$prepare(Matrix4fc view, CallbackInfoReturnable<ChunkSectionsToRender> result) {
		damascium$terrain = null;
		if (Engine.current() != null) {
			var atlas = Version.blocks(textureManager);
			result.setReturnValue(new ChunkSectionsToRender(atlas, new EnumMap<>(ChunkSectionLayer.class), 0, new GpuBufferSlice[0]));
			if (Engine.current().isForPack()) {
				// PackTerrain does it, once the pack knows how the picture looks
				return;
			}
			var place = levelRenderState.cameraRenderState.pos;
			damascium$terrain = Engine.current().prepare(new Matrix4f(view), place, atlas.getWidth(0), atlas.getHeight(0),
					gameRenderer.mainRenderTarget().width, gameRenderer.mainRenderTarget().height);
			damascium$terrain.goOnWith(GameAround.beyond(Engine.current(), view, Engine.current().projection(), place));
		}
	}

	@WrapOperation(
			method = "lambda$addMainPass$0",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/textures/GpuSampler;)V"))
	private void damascium$draw(ChunkSectionsToRender sections, ChunkSectionLayerGroup group, GpuSampler sampler,
			Operation<Void> original) {
		var ofPack = PackTerrain.current();
		if (ofPack != null) {
			ofPack.draw(group);
			return;
		}
		if (Engine.current() == null) {
			original.call(sections, group, sampler);
			return;
		}
		if (damascium$terrain == null) {
			// The pack broke in the middle of the picture, and Minecraft has nothing of its own to draw
			return;
		}
		var into = group.outputTarget();
		damascium$terrain.draw(group, sections.textureView(), sampler, gameRenderer.lightmap(),
				SharedConstants.DEBUG_HOTKEYS && Minecraft.getInstance().wireframe,
				into.getColorTextureView(), into.getDepthTextureView());
	}
}
