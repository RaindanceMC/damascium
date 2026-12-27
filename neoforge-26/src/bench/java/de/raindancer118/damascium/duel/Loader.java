package de.raindancer118.damascium.duel;

import net.neoforged.fml.loading.FMLLoader;

/** What the duel needs from the mod loader. */
final class Loader {
	private Loader() {}

	static boolean isLoaded(String mod) {
		return FMLLoader.getCurrent().getLoadingModList().getModFileById(mod) != null;
	}
}
