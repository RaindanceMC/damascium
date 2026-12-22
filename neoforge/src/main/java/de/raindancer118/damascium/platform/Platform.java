package de.raindancer118.damascium.platform;

import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;

/** What the mod loader knows. Every class in this package exists once per loader, with the same methods. */
public final class Platform {
	private Platform() {
	}

	public static Path configFolder() {
		return FMLPaths.CONFIGDIR.get();
	}

	/** Works from the very beginning, also while mixins are being chosen. */
	public static boolean isLoaded(String mod) {
		return LoadingModList.get().getModFileById(mod) != null;
	}

	/** @return the version of Damascium */
	public static String version() {
		return LoadingModList.get().getModFileById("damascium").versionString();
	}
}
