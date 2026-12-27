package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.QuadInstance;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;

/** Takes the quads of blocks from Minecraft, if they {@link Additions#drawsItself draw themselves}. */
final class BlockOutput implements BlockQuadOutput {
	private final MeshSink sink;
	private final int[] colors = new int[4];
	private final int[] light = new int[4];
	private MeshStyle style;
	private ModelBlockRenderer renderer;
	private int layer;

	BlockOutput(MeshSink sink) {
		this(sink, Layer.OWN);
	}

	/** @param layer where all quads belong, or {@link Layer#OWN} */
	BlockOutput(MeshSink sink, int layer) {
		this.sink = sink;
		this.layer = layer;
	}

	void block(Region region, BlockTraits traits, BlockPos pos, int x, int y, int z) {
		if (style != region.style) {
			style = region.style;
			renderer = new ModelBlockRenderer(style.smoothLight(), true, style.models().colors());
		}
		layer = traits.layer;
		renderer.tesselateBlock(this, x, y, z, region, pos, traits.state, traits.model, traits.state.getSeed(pos));
	}

	@Override
	public void put(float x, float y, float z, BakedQuad quad, QuadInstance look) {
		var baked = PackedQuad.of(quad);
		for (int i = 0; i < 4; i++) {
			int color = Additions.color(quad, i, Version.color(look, i));
			colors[i] = MeshSink.stored(color) | color & 0xFF000000;
			light[i] = look.getLightCoordsWithEmission(i, baked.emission);
		}
		int to = layer == Layer.OWN ? baked.layer : layer;
		if (baked.movable && x == (int) x && y == (int) y && z == (int) z) {
			sink.quad(baked, to, (int) x, (int) y, (int) z, colors, light);
		} else {
			sink.quad(baked, to, Version.stored(x), Version.stored(y), Version.stored(z), colors, light);
		}
	}
}
