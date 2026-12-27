package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import de.raindancer118.damascium.engine.PipelineCopy;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.resources.Identifier;

/** Rain and snow that leave their depth behind. Minecraft itself no longer needs that, but some packs ask for it. */
public final class DeepRain {
	private static final RenderPipeline USUAL = RenderPipelines
			.particle(new RenderPipelines.ParticleParameters(ParticleRenderPipelineVariant.WEATHER, null));
	public static final RenderPipeline PIPELINE = PipelineCopy.from(USUAL)
			.withLocation(Identifier.fromNamespaceAndPath("damascium", "deep_rain")).withVertexBinding(0, DefaultVertexFormat.PARTICLE)
			.withDepthStencilState(new DepthStencilState(USUAL.getDepthStencilState().depthTest(), true)).build();

	private DeepRain() {}
}
