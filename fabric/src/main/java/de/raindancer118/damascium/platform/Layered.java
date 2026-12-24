package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Opens the layer that each quad of a model wants. Outside of Minecraft's own chunks the rendering API puts all of them into one. Only
 * loaded if the API is there.
 */
final class Layered extends ForwardingBakedModel {
	private final Function<RenderType, VertexConsumer> layers;

	/** @param layers see {@link Additions#draw} */
	Layered(BakedModel model, Function<RenderType, VertexConsumer> layers) {
		wrapped = model;
		this.layers = layers;
	}

	@Override
	public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random,
			RenderContext context) {
		// The first transform is the last to see a quad, right before it is drawn
		context.pushTransform(quad -> {
			layers.apply(quad.material().blendMode().blockRenderLayer);
			return true;
		});
		try {
			super.emitBlockQuads(level, state, pos, random, context);
		} finally {
			context.popTransform();
		}
	}
}
