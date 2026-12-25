package de.raindancer118.damascium.platform;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** What the mod loader knows. Every class in this package exists once per loader, with the same methods. */
public final class Platform {
	private Platform() {}

	public static Path configFolder() {
		return FabricLoader.getInstance().getConfigDir();
	}

	/** @return where a file or folder of our jar can be read */
	public static Path resource(String path) {
		return FabricLoader.getInstance().getModContainer("damascium").orElseThrow().findPath(path).orElseThrow();
	}

	/** Works from the very beginning, also while mixins are being chosen. */
	public static boolean isLoaded(String mod) {
		return FabricLoader.getInstance().isModLoaded(mod);
	}

	/** @return the version of Damascium */
	public static String version() {
		return FabricLoader.getInstance().getModContainer("damascium").orElseThrow().getMetadata().getVersion().getFriendlyString();
	}
}
