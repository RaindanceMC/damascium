package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** A resource pack with a shader for terrain is on while the world begins, and is taken off in it: {@code -Dduel.ownterrain=true}. */
final class OwnTerrain {
	private static final boolean IS_WANTED = Boolean.getBoolean("duel.ownterrain");
	private static final String NAME = "own-terrain";
	private static final String SHADER = "shaders/core/terrain.vsh";

	private static CompletableFuture<Void> loading;

	private OwnTerrain() {}

	/** @return whether the world can begin */
	static boolean isOn(Minecraft game) {
		if (IS_WANTED && loading == null) {
			write(game);
			var packs = game.getResourcePackRepository();
			packs.reload();
			if (!packs.addPack("file/" + NAME)) {
				throw new IllegalStateException("Minecraft does not find the resource pack");
			}
			loading = game.reloadResourcePacks();
		}
		return !IS_WANTED || loading.isDone();
	}

	/** Minecraft's own shader with one more line, so it draws the same. */
	private static void write(Minecraft game) {
		var folder = game.getResourcePackDirectory().resolve(NAME);
		var file = folder.resolve("assets/minecraft").resolve(SHADER);
		try (var theirs = game.getResourceManager().open(Identifier.withDefaultNamespace(SHADER))) {
			Files.createDirectories(file.getParent());
			Files.writeString(file, new String(theirs.readAllBytes()) + "\nconst float OWN = 1.0;\n");
			Files.writeString(folder.resolve("pack.mcmeta"),
					"{\"pack\": {\"description\": \"Own terrain\", \"min_format\": 65, \"max_format\": 9999}}");
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	static void takeOff(Minecraft game) {
		if (IS_WANTED) {
			System.out.println("DUEL takes off the resource pack, terrain " + Switches.sections());
			game.getResourcePackRepository().removePack("file/" + NAME);
			game.reloadResourcePacks();
		}
	}
}
