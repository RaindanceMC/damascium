package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Takes the quads of liquids from Minecraft, corner by corner. */
final class LiquidOutput implements FluidRenderer.Output, VertexConsumer {
	private final MeshSink sink;
	private BlockModels models;
	private FluidRenderer renderer;
	private int layer;
	private int corners;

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

	@Override
	public VertexConsumer getBuilder(ChunkSectionLayer type) {
		start(Layer.of(type));
		return this;
	}

	void start(int layer) {
		this.layer = layer;
		corners = 0;
	}

	/** The colour is already as dark as it gets. */
	@Override
	public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY,
			float normalZ) {
		Quads.corner(sink.quad, corners * Quads.CORNER_INTS, x, y, z, MeshSink.stored(color) | 0xFF000000, u, v, light);
		if (++corners == 4) {
			corners = 0;
			sink.liquid(layer);
		}
	}

	private static VertexConsumer nobodyDoes() {
		throw new UnsupportedOperationException("Minecraft hands over whole corners");
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setColor(int color) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setUv2(int block, int sky) {
		return nobodyDoes();
	}

	/** Not there in 26.2. */
	public VertexConsumer setUv3(float u, float v) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return nobodyDoes();
	}

	@Override
	public VertexConsumer setLineWidth(float width) {
		return nobodyDoes();
	}
}
