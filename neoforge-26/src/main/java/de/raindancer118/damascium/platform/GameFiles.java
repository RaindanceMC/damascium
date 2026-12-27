package de.raindancer118.damascium.platform;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import net.neoforged.fml.loading.FMLLoader;

/** What the game itself brings along. NeoForge replaces some of it, like the shader for terrain in 26.4.1. */
public final class GameFiles {
	private GameFiles() {}

	/**
	 * @param path as in the jar
	 * @return null if there is no such file
	 */
	public static InputStream open(String path) throws IOException {
		for (var mod : List.of("neoforge", "minecraft")) {
			var file = FMLLoader.getCurrent().getLoadingModList().getModFileById(mod);
			var content = file == null ? null : file.getFile().getContents().openFile(path);
			if (content != null) {
				return content;
			}
		}
		return null;
	}
}
