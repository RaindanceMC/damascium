package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.neoforged.fml.loading.LoadingModList;

/** What the duel needs from the mod loader. Fabric has its own. */
final class Loader {
	private static final int HEIGHT = 175;

	private Loader() {
	}

	static boolean isLoaded(String mod) {
		return LoadingModList.get().getModFileById(mod) != null;
	}

	/** Builds scenes made of other mods. Called on the server thread, once the place is loaded. */
	static void build(String scene, MinecraftServer server, int x, int z) {
		if (scene.equals("factory")) {
			Factory.build(server, x - 42, HEIGHT, z - 46);
		} else if (scene.equals("moving")) {
			Factory.buildCarousel(server, x - 6, HEIGHT, z - 10);
		} else if (scene.equals("steam")) {
			try {
				for (var line : Files.readAllLines(Path.of(System.getProperty("duel.steam")))) {
					if (line.startsWith("execute")) {
						server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), line);
					}
				}
			} catch (IOException failure) {
				throw new IllegalStateException(failure);
			}
			if (server.overworld().getEntities(EntityType.MARKER, marker -> marker.getTags().contains("steam")).isEmpty()) {
				throw new IllegalStateException("The steam engines were not built");
			}
		}
	}

	/** Sets them in motion, some seconds later. */
	static void start(String scene, MinecraftServer server, int x, int z) {
		if (scene.equals("factory")) {
			Factory.assemble(server, x - 42, HEIGHT, z - 46);
		} else if (scene.equals("moving")) {
			Factory.startCarousel(server, x - 6, HEIGHT, z - 10);
		}
	}
}
