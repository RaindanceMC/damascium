package de.raindancer118.damascium.engine;

import java.io.IOException;

/** The files of Minecraft that shaders include. */
final class ShaderIncludes {
	private ShaderIncludes() {}

	static String text(String file) throws IOException {
		return AdaptedShaders.read("/assets/minecraft/shaders/include/" + file);
	}
}
