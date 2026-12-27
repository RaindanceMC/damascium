package de.raindancer118.damascium.platform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;

/** What the mod loader knows. Every class in this package exists once per loader, with the same methods. */
public final class Platform {
	/** Our jar opened as a folder, or the folder with our resources while we develop. Null until somebody asks. */
	private static Path resources;

	private Platform() {}

	public static Path configFolder() {
		return FMLPaths.CONFIGDIR.get();
	}

	/** @return where a file or folder of our jar can be read */
	public static synchronized Path resource(String path) {
		if (resources == null) {
			try {
				for (var root : FMLLoader.getCurrent().getLoadingModList().getModFileById("damascium").getFile().getContents()
						.getContentRoots()) {
					var folder = Files.isDirectory(root) ? root : FileSystems.newFileSystem(root).getRootDirectories().iterator().next();
					if (Files.exists(folder.resolve(path))) {
						resources = folder;
					}
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return resources.resolve(path);
	}

	/** Works from the very beginning, also while mixins are being chosen. */
	public static boolean isLoaded(String mod) {
		return FMLLoader.getCurrent().getLoadingModList().getModFileById(mod) != null;
	}

	/** @return the version of Damascium */
	public static String version() {
		return FMLLoader.getCurrent().getLoadingModList().getModFileById("damascium").versionString();
	}
}
