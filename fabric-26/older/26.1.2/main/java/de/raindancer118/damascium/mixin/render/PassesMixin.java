package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.textures.GpuSampler;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.PackTerrain;
import de.raindancer118.damascium.engine.Terrain;
import de.raindancer118.damascium.horizon.GameAround;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft opens a pass per group of layers here, and what it draws in there is a record. So the engine takes the place of the whole pass.
 */
@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class PassesMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Unique
	private Terrain damascium$terrain;

	/** Minecraft makes its list earlier, when nobody knows the projection yet. It finds no sections and leaves the list empty. */
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void damascium$prepare(CallbackInfo ci, @Local(argsOnly = true) CameraRenderState camera,
			@Local(argsOnly = true) Matrix4fc view) {
		damascium$terrain = null;
		// With a pack PackTerrain does it, once the pack knows how the picture looks
		if (Engine.current() != null && !Engine.current().isForPack()) {
			var atlas = Version.blocks(minecraft.getTextureManager());
			var into = minecraft.getMainRenderTarget();
			damascium$terrain = Engine.current().prepare(new Matrix4f(view), camera.pos, atlas.getWidth(0), atlas.getHeight(0), into.width,
					into.height);
			damascium$terrain.goOnWith(GameAround.beyond(Engine.current(), view, Engine.current().projection(), camera.pos));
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
		damascium$terrain.draw(group, sections.textureView(), sampler, minecraft.gameRenderer.lightmap(),
				SharedConstants.DEBUG_HOTKEYS && minecraft.wireframe,
				into.getColorTextureView(), into.getDepthTextureView());
	}
}
