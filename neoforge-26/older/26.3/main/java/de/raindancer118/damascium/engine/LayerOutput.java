package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

/** Takes corners from mods, which may hand over their pieces in any order. A corner is complete once the next one starts. */
final class LayerOutput implements VertexConsumer {
	private final MeshSink sink;
	private final int layer;
	/** Mods may write to several layers at the same time. */
	private final int[] quad = new int[Quads.INTS];
	private int corners;
	private float x;
	private float y;
	private float z;
	private int color;
	private float u;
	private float v;
	private int light;

	LayerOutput(ChunkSectionLayer layer, MeshSink sink) {
		this.sink = sink;
		this.layer = Layer.of(layer);
	}

	void finish() {
		if (corners == 0) {
			return;
		}
		Quads.corner(quad, (corners - 1) * Quads.CORNER_INTS, x, y, z, color, u, v, light);
		if (corners == 4) {
			corners = 0;
			System.arraycopy(quad, 0, sink.quad, 0, Quads.INTS);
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

	/** Not there in 26.2. */
	public VertexConsumer setUv3(float u, float v) {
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
