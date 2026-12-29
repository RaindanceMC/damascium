package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sable draws the sections of its ships itself, right behind those of the world and past everything that hands draws to a pack. Without
 * this they end up in the buffers of the pack with Minecraft's shader, and look like noise.
 */
@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData", remap = false)
abstract class SableMixin {
	/** The values stay in the uniforms, where {@link #damascium$section} reads them. The program they are meant for is not bound. */
	@WrapWithCondition(
			method = "renderChunkedSubLevel",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/Uniform;upload()V", remap = true),
			require = 0)
	private boolean damascium$upload(Uniform uniform) {
		return !Frame.isDrawing();
	}

	@WrapWithCondition(
			method = "renderChunkedSubLevel",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V", remap = true),
			require = 0)
	private boolean damascium$section(VertexBuffer buffer, @Local(argsOnly = true) RenderType type,
			@Local(argsOnly = true) ShaderInstance shader) {
		if (!Frame.isDrawing() || shader.MODEL_VIEW_MATRIX == null || shader.CHUNK_OFFSET == null) {
			return true;
		}
		// With the place and the turn of the ship
		var view = new Matrix4f(shader.MODEL_VIEW_MATRIX.getFloatBuffer().position(0));
		var offset = shader.CHUNK_OFFSET.getFloatBuffer();
		return !Frame.section(buffer, type, offset.get(0), offset.get(1), offset.get(2), view, RenderSystem.getProjectionMatrix(), shader);
	}
}
