package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.stream.Stream;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.OptionsRenderState;

/** For everybody who wants a pipeline like one of Minecraft's. */
public final class PipelineCopy {
	private PipelineCopy() {}

	/** @return everything but the vertices */
	public static RenderPipeline.Builder from(RenderPipeline pipeline) {
		return RenderPipeline.builder(Pipelines.everythingOf(pipeline));
	}

	/** @return all of Minecraft's for its plain graphics */
	public static Stream<RenderPipeline> all() {
		var plain = new OptionsRenderState();
		plain.cloudStatus = CloudStatus.FANCY;
		return Stream.concat(RenderPipelines.staticPipelinesToPrecompile(),
				RenderPipelines.dynamicPipelinesToPrecompile(new ShaderManager.PipelineCompilationContext(plain, false)))
				.map(PipelineCache.Key::pipeline);
	}
}
