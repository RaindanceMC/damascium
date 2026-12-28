package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Draws every streak of a picture for each entry of {@link RainColumns}. */
final class RainPainter {
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("damascium", "core/rain");
	private static final VertexFormat ENTRY = VertexFormat.builder(1).addAttribute("Start", GpuFormat.RGBA32_FLOAT)
			.addAttribute("End", GpuFormat.RGBA32_FLOAT).addAttribute("Across", GpuFormat.RGBA32_FLOAT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM).addAttribute("Light", GpuFormat.RG16_SINT).build();
	private static final String STREAKS = "Streaks";

	private RainPainter() {}

	/** To be called before the pass. */
	static GpuBufferSlice transform() {
		return RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy());
	}

	/** @param boxes the streaks */
	static void paint(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transform, GpuBuffer entries, int first, int count,
			int streaks, GpuBuffer boxes,
			GpuTextureView texture, GpuSampler sampler) {
		pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("DynamicTransforms", transform);
		pass.setUniform(STREAKS, boxes);
		pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(),
				RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		pass.setUniform("Sampler0", texture, sampler);
		pass.setVertexBuffer(0, entries.slice((long) first * RainColumns.BYTES, (long) count * RainColumns.BYTES));
		pass.draw(6 * streaks, count, 0, 0);
	}

	/** @param suffix what its name ends with */
	static RenderPipeline like(RenderPipeline minecrafts, String suffix) {
		return RenderPipeline.builder(Pipelines.everythingOf(minecrafts))
				.withLocation(Identifier.fromNamespaceAndPath("damascium", minecrafts.getLocation().getPath() + suffix))
				.withVertexShader(SHADER).withFragmentShader(SHADER).withVertexBinding(0, ENTRY)
				.withBindGroupLayout(BindGroupLayout.builder().withUniform(STREAKS, UniformType.UNIFORM_BUFFER).build())
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
	}
}
