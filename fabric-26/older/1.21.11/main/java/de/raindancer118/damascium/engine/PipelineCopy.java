package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.util.Optional;

/** What {@link Pipelines} starts with. */
public final class PipelineCopy {
	/** Only for its name, {@link DirectDraws} says where it comes from. Of what Minecraft does not know it sets up nothing valid. */
	static final VertexFormat SECTION = VertexFormat.builder().add("Section", VertexFormatElement.UV0).build();

	private PipelineCopy() {}

	public static RenderPipeline.Builder from(RenderPipeline pipeline) {
		// Minecraft forgets the last two when it takes over a snippet
		return RenderPipeline
				.builder(new RenderPipeline.Snippet(Optional.of(pipeline.getVertexShader()), Optional.of(pipeline.getFragmentShader()),
						Optional.of(pipeline.getShaderDefines()),
						Optional.of(pipeline.getSamplers()), Optional.of(pipeline.getUniforms()), pipeline.getBlendFunction(),
						Optional.of(pipeline.getDepthTestFunction()),
						Optional.of(pipeline.getPolygonMode()), Optional.of(pipeline.isCull()), Optional.of(pipeline.isWriteColor()),
						Optional.of(pipeline.isWriteAlpha()),
						Optional.of(pipeline.isWriteDepth()), Optional.of(pipeline.getColorLogic()),
						Optional.of(pipeline.getVertexFormat()), Optional.of(pipeline.getVertexFormatMode())))
				.withPolygonMode(pipeline.getPolygonMode())
				.withDepthBias(pipeline.getDepthBiasScaleFactor(), pipeline.getDepthBiasConstant());
	}
}
