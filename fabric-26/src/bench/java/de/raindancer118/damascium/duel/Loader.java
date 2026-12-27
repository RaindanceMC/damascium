package de.raindancer118.damascium.duel;

import net.fabricmc.loader.api.FabricLoader;

/** What the duel needs from the mod loader. */
final class Loader {
	private Loader() {}

	static boolean isLoaded(String mod) {
		return FabricLoader.getInstance().isModLoaded(mod);
	}
}
