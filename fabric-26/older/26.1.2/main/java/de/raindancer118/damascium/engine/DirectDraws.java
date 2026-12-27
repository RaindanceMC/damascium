package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Map;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;

/**
 * Draws past Minecraft, which knows no attributes of whole instances, no draws from a buffer and no texel buffers of large numbers until
 * 26.2. Whoever uses this lets Minecraft draw nothing at all first, see {@link #prepare}, so that everything else is ready.
 */
final class DirectDraws {
	/** For draws with one attribute, the place that everything in the instance is counted from. */
	private static int places;

	private DirectDraws() {}

	/** @return what the shaders of the pipeline read, or null if the graphics card does not take them */
	static Map<String, Uniform> uniforms(RenderPipeline pipeline) {
		var compiled = (GlRenderPipeline) RenderSystem.getDevice().precompilePipeline(pipeline);
		return compiled.isValid() ? compiled.program().getUniforms() : null;
	}

	/** @param instances what {@link #draw} takes its places from. NeoForge may check that there is something */
	static void prepare(RenderPass pass, GpuBuffer instances) {
		pass.setVertexBuffer(0, instances);
		pass.drawIndexed(0, 0, 0, 1);
	}

	/** Minecraft just bound the buffer as single bytes. */
	static void widen(Uniform uniform, int format, GpuBuffer buffer) {
		if (uniform instanceof Uniform.Utb there) {
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + there.samplerIndex());
			GL31C.glTexBuffer(GL31C.GL_TEXTURE_BUFFER, format, handle(buffer));
		}
	}

	static int handle(GpuBuffer buffer) {
		return ((GlBuffer) buffer).handle;
	}

	/** @param first the byte where the place of the first instance starts, four whole numbers */
	static void draw(GpuBuffer instances, long first, GpuBufferSlice commands, GpuBuffer indices, IndexType indexType) {
		if (places == 0) {
			places = GlStateManager._glGenVertexArrays();
		}
		GlStateManager._glBindVertexArray(places);
		GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, handle(indices));
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, handle(instances));
		GL20C.glEnableVertexAttribArray(0);
		GL30C.glVertexAttribIPointer(0, 4, GL11C.GL_INT, 0, first);
		GL33C.glVertexAttribDivisor(0, 1);
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, handle(commands.buffer()));
		GL43C.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GlConst.toGl(indexType), commands.offset(),
				(int) (commands.length() / SectionsInView.COMMAND_BYTES), SectionsInView.COMMAND_BYTES);
		GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, 0);
	}
}
