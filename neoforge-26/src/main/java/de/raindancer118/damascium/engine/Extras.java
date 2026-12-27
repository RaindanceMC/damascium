package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.neoforged.neoforge.client.ClientHooks;

/** What mods add to a section although it belongs to none of its blocks. */
final class Extras {
	/** Hands everything over instead of collecting it. */
	private static final class Layered extends SectionBufferBuilder {
		private final ChunkSectionLayer layer;
		private final BlockOutput blocks;
		private final LiquidOutput liquids;

		Layered(ChunkSectionLayer layer, MeshSink sink) {
			super(null, PrimitiveTopology.QUADS, layer);
			this.layer = layer;
			blocks = new BlockOutput(sink, Layer.of(layer));
			liquids = new LiquidOutput(sink);
		}

		@Override
		public void addQuad(float x, float y, float z, BakedQuad quad, QuadInstance look) {
			blocks.put(x, y, z, quad, look);
		}

		@Override
		public void addFluidQuad(float x, float y, float z, BakedQuad quad, int color, int brightness, int light) {
			liquids.put(layer, x, y, z, quad, color, brightness, light);
		}
	}

	private Extras() {}

	static void draw(Region region, MeshSink sink) {
		var style = region.style;
		region.drawExtras((extra, level) -> ClientHooks.addAdditionalGeometry(List.of(extra), layer -> new Layered(layer, sink), level,
				new ModelBlockRenderer(style.smoothLight(), true, style.models().colors())));
	}
}
