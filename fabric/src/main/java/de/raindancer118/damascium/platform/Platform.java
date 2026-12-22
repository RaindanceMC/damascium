package de.raindancer118.damascium.platform;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** What the mod loader knows. Every class in this package exists once per loader, with the same methods. */
public final class Platform {
	private Platform() {
	}

	public static Path configFolder() {
		return FabricLoader.getInstance().getConfigDir();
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
