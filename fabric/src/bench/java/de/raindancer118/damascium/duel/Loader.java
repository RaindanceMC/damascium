package de.raindancer118.damascium.duel;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

/** What the duel needs from the mod loader. NeoForge has its own. */
final class Loader {
	private Loader() {
	}

	static boolean isLoaded(String mod) {
		return FabricLoader.getInstance().isModLoaded(mod);
	}

	/** Builds scenes made of other mods. Called on the server thread, once the place is loaded. */
	static void build(String scene, MinecraftServer server, int x, int z) {
	}

	/** Sets them in motion, some seconds later. */
	static void start(String scene, MinecraftServer server, int x, int z) {
	}
}
