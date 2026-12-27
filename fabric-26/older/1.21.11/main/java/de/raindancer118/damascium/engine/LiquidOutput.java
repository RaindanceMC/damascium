package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Takes the quads of liquids from Minecraft, corner by corner and piece by piece. */
final class LiquidOutput implements VertexConsumer {
	private final MeshSink sink;
	private LiquidBlockRenderer renderer;
	private int layer;
	private int corners;
	private float x;
	private float y;
	private float z;
	private int color;
	private float u;
	private float v;
	private int light;

	LiquidOutput(MeshSink sink) {
		this.sink = sink;
	}

	void begin(BlockModels models) {
		renderer = models.fluids();
	}

	void liquid(BlockAndTintGetter level, BlockPos pos, BlockState state, int layer) {
		start(layer);
		if (!Additions.draw(level, pos, this, state)) {
			renderer.tesselate(level, pos, this, state, state.getFluidState());
		}
		finish();
	}

	void start(int layer) {
		this.layer = layer;
		corners = 0;
	}

	/** A corner is complete once the next one starts, because the pieces may come in any order. */
	void finish() {
		if (corners == 0) {
			return;
		}
		Quads.corner(sink.quad, (corners - 1) * Quads.CORNER_INTS, x, y, z, color, u, v, light);
		if (corners == 4) {
			corners = 0;
			sink.liquid(layer);
		}
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		finish();
		corners++;
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}

	/** It is already as dark as it gets. */
	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		color = red & 0xFF | (green & 0xFF) << 8 | (blue & 0xFF) << 16 | 0xFF000000;
		return this;
	}

	@Override
	public VertexConsumer setColor(int color) {
		this.color = MeshSink.stored(color) | 0xFF000000;
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		this.u = u;
		this.v = v;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int block, int sky) {
		light = block & 0xFFFF | sky << 16;
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}

	@Override
	public VertexConsumer setLineWidth(float width) {
		return this;
	}
}
