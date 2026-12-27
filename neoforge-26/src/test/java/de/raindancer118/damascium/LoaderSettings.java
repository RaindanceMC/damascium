package de.raindancer118.damascium;

import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.config.NeoForgeClientConfig;

/** Without a window NeoForge does not read its settings for players. */
public final class LoaderSettings {
	private LoaderSettings() {}

	/** Gives them the values a new player has. */
	public static void load() {
		if (!NeoForgeClientConfig.SPEC.isLoaded()) {
			ConfigTracker.INSTANCE.loadConfigs(ModConfig.Type.CLIENT, FMLPaths.CONFIGDIR.get());
		}
	}
}
