package de.raindancer118.damascium.engine;

import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.neoforged.neoforge.client.ClientHooks;

/** What mods add to a section although it belongs to none of its blocks. */
final class Extras {
	private Extras() {}

	static void draw(Region region, MeshSink sink) {
		var style = region.style;
		region.drawExtras((extra, level) -> {
			var layers = new EnumMap<ChunkSectionLayer, LayerOutput>(ChunkSectionLayer.class);
			ClientHooks.addAdditionalGeometry(List.of(extra), layer -> layers.computeIfAbsent(layer, its -> new LayerOutput(its, sink)),
					level,
					new ModelBlockRenderer(style.smoothLight(), true, style.models().colors()));
			layers.values().forEach(LayerOutput::finish);
		});
	}
}
