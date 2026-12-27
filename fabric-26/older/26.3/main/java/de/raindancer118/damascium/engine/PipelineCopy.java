package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.stream.Stream;
import net.minecraft.client.renderer.RenderPipelines;

/** For everybody who wants a pipeline like one of Minecraft's. */
public final class PipelineCopy {
	private PipelineCopy() {}

	/** @return everything but the vertices */
	public static RenderPipeline.Builder from(RenderPipeline pipeline) {
		return RenderPipeline.builder(Pipelines.everythingOf(pipeline));
	}

	/** @return all of Minecraft's */
	public static Stream<RenderPipeline> all() {
		return RenderPipelines.requiredPipelines().stream();
	}
}
