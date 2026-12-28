package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;

/** Draws every streak of a picture for each entry of {@link RainColumns}. */
final class RainPainter {
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/rain");
	/** Only for the names, {@link #connect} says where they are and what they are. */
	private static final VertexFormat ENTRY = VertexFormat.builder().add("Start", VertexFormatElement.COLOR)
			.add("End", VertexFormatElement.COLOR).add("Across", VertexFormatElement.COLOR).add("Color", VertexFormatElement.COLOR)
			.add("Light", VertexFormatElement.COLOR).build();
	private static final String STREAKS = "Streaks";
	private static final Vector4f WHITE = new Vector4f(1);
	/** Ours, because all of it are attributes of whole instances. */
	private static int attributes;

	private RainPainter() {}

	/** To be called before the pass. */
	static GpuBufferSlice transform() {
		return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewMatrixCopy()), WHITE, new Vector3f(),
				new Matrix4f());
	}

	/** @param boxes the streaks */
	static void paint(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transform, GpuBuffer entries, int first, int count,
			int streaks, GpuBuffer boxes, GpuTextureView texture, GpuSampler sampler) {
		if (DirectDraws.uniforms(pipeline) == null) {
			return;
		}
		pass.setPipeline(pipeline);
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", transform);
		pass.setUniform(STREAKS, boxes);
		pass.bindTexture("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		pass.bindTexture("Sampler0", texture, sampler);
		// Nothing at all, see DirectDraws. The buffer is there for Minecraft's checks
		pass.setVertexBuffer(0, entries);
		pass.draw(0, 0);
		connect(entries, (long) first * RainColumns.BYTES);
		GL31C.glDrawArraysInstanced(GL11C.GL_TRIANGLES, 0, 6 * streaks, count);
	}

	private static void connect(GpuBuffer entries, long from) {
		if (attributes == 0) {
			attributes = GlStateManager._glGenVertexArrays();
			GlStateManager._glBindVertexArray(attributes);
			for (int i = 0; i < 5; i++) {
				GL20C.glEnableVertexAttribArray(i);
				GL33C.glVertexAttribDivisor(i, 1);
			}
		}
		GlStateManager._glBindVertexArray(attributes);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, DirectDraws.handle(entries));
		for (int i = 0; i < 3; i++) {
			GL20C.glVertexAttribPointer(i, 4, GL11C.GL_FLOAT, false, RainColumns.BYTES, from + 16L * i);
		}
		GL20C.glVertexAttribPointer(3, 4, GL11C.GL_UNSIGNED_BYTE, true, RainColumns.BYTES, from + 48);
		GL30C.glVertexAttribIPointer(4, 2, GL11C.GL_SHORT, RainColumns.BYTES, from + 52);
	}

	/** @param suffix what its name ends with */
	static RenderPipeline like(RenderPipeline minecrafts, String suffix) {
		return PipelineCopy.from(minecrafts)
				.withLocation(Identifier.fromNamespaceAndPath("damascium", minecrafts.getLocation().getPath() + suffix))
				.withVertexShader(SHADER).withFragmentShader(SHADER).withUniform(STREAKS, UniformType.UNIFORM_BUFFER)
				.withVertexFormat(ENTRY, PrimitiveTopology.TRIANGLES).build();
	}
}
