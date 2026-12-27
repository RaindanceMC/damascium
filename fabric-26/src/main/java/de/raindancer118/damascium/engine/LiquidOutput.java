package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Takes the quads of liquids from Minecraft. */
final class LiquidOutput implements FluidRenderer.Output {
	private final MeshSink sink;
	private BlockModels models;
	private FluidRenderer renderer;

	LiquidOutput(MeshSink sink) {
		this.sink = sink;
	}

	void begin(BlockModels models) {
		this.models = models;
		renderer = new FluidRenderer(models.fluids());
	}

	/** @param layer the one it goes to, if Minecraft does not say it */
	void liquid(BlockAndTintGetter level, BlockPos pos, BlockState state, int layer) {
		if (!Additions.draw(renderer, models.fluids(), level, pos, this, state)) {
			renderer.tesselate(level, pos, this, state, state.getFluidState());
		}
	}

	/** All corners are lit the same. The block always lies on the grid. */
	@Override
	public void put(ChunkSectionLayer type, float x, float y, float z, BakedQuad from, int color, int brightness, int light) {
		int[] quad = sink.quad;
		int word = MeshSink.stored(color) | brightness << 24;
		int moveXY = (int) x << 11 | (int) y << 27;
		int moveZ = (int) z << 11;
		for (int i = 0; i < 4; i++) {
			var position = from.position(i);
			long uv = from.packedUV(i);
			int corner = i * Quads.CORNER_INTS;
			// Rounded before it is moved, so it looks the same in every block
			Quads.corner(quad, corner, position.x(), position.y(), position.z(), word, UVPair.unpackU(uv), UVPair.unpackV(uv), light);
			quad[corner] += moveXY;
			quad[corner + 1] += moveZ;
		}
		sink.liquid(Layer.of(type));
	}
}
