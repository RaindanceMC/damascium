package de.raindancer118.damascium.ui;

import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.client.PreferredGraphicsApi;

/** The choice between OpenGL and Vulkan. It takes effect at the next start. */
final class GraphicsLibrary {
	private GraphicsLibrary() {}

	static List<List<Option<?>>> groups(Options options) {
		var api = options.preferredGraphicsBackend();
		// Minecraft's own German name for it does not fit beside the three choices
		return List.of(List.of(new Option.Pick<>(Words.of("option.graphicsApi"), About.of("graphicsApi"),
				List.of(PreferredGraphicsApi.values()), choice -> choice.caption().getString(), api::get, api::set)));
	}
}
