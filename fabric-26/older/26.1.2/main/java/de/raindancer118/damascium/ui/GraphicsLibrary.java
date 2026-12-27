package de.raindancer118.damascium.ui;

import java.util.List;
import net.minecraft.client.Options;

/** The choice between OpenGL and Vulkan. Until 26.2 there is only OpenGL. */
final class GraphicsLibrary {
	private GraphicsLibrary() {}

	static List<List<Option<?>>> groups(Options options) {
		return List.of();
	}
}
