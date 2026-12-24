package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Preparation;
import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipFile;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.LoggerFactory;

/** The folder shader packs are put into, and who draws with them. */
final class PackFolder {
	/** null until somebody can */
	static ShaderPacks packs;

	/** Everything the page shows that can change without a click. */
	record State(List<String> names, String selected, String problem, boolean prepares) {}

	private PackFolder() {}

	static State state() {
		return packs == null ? null
				: new State(List.copyOf(packs.packs()), packs.selected(), packs.problem(), Settings.get().prepareShaders);
	}

	static String label(String pack) {
		return pack.replaceFirst("(?i)\\.zip$", "");
	}

	/** How far its shaders are, an empty text for a pack that is not prepared */
	static String progress(String pack) {
		var progress = Preparation.of(pack);
		if (progress == null) {
			return "";
		}
		return switch (progress.stage()) {
			case WAITING -> Words.of("state.waiting");
			case WORKING -> (progress.total() == 0 ? 0 : 100 * progress.done() / progress.total()) + " %";
			case READY -> Words.of("state.ready");
			case BROKEN -> Words.of("state.broken");
		};
	}

	/**
	 * Puts a pack that was dropped onto the window into the folder. One that is there already stays as it is, the new one gets a number.
	 *
	 * @return its name there, or null if it is no pack
	 */
	static String add(Path pack, Path folder) throws IOException {
		if (!isPack(pack)) {
			return null;
		}
		var name = pack.getFileName().toString();
		if (folder.toAbsolutePath().equals(pack.toAbsolutePath().getParent())) {
			return name;
		}
		Files.createDirectories(folder);
		var free = name;
		for (int i = 2; Files.exists(folder.resolve(free)); i++) {
			free = label(name) + " " + i + name.substring(label(name).length());
		}
		var to = folder.resolve(free);
		if (Files.isDirectory(pack)) {
			try (var files = Files.walk(pack)) {
				for (var file : (Iterable<Path>) files::iterator) {
					Files.copy(file, to.resolve(pack.relativize(file).toString()));
				}
			}
		} else {
			Files.copy(pack, to);
		}
		return free;
	}

	private static boolean isPack(Path file) {
		if (Files.isDirectory(file)) {
			return Files.isDirectory(file.resolve("shaders"));
		}
		if (!file.toString().endsWith(".zip")) {
			return false;
		}
		// Some authors zip the folder around it as well
		try (var zip = new ZipFile(file.toFile())) {
			return zip.stream().anyMatch(entry -> ("/" + entry.getName()).contains("/shaders/"));
		} catch (IOException noZip) {
			return false;
		}
	}

	/** Asks for a file in the window that the system has for that. It holds up whoever opens it, so the game must not. */
	static void choose(boolean save, String name, Consumer<Path> then) {
		var title = Words.of(save ? "option.savePack" : "option.loadPack");
		Thread.ofPlatform().daemon().name("Damascium file window").start(() -> {
			String chosen;
			try (var stack = MemoryStack.stackPush()) {
				var filter = stack.pointers(stack.UTF8("*.txt"));
				var start = Shading.folder().resolve(name).toString();
				chosen = save ? TinyFileDialogs.tinyfd_saveFileDialog(title, start, filter, null)
						: TinyFileDialogs.tinyfd_openFileDialog(title, Shading.folder() + "/", filter, null, false);
			}
			if (chosen != null) {
				Minecraft.getInstance().execute(() -> then.accept(Path.of(chosen)));
			}
		});
	}

	static void open() {
		var folder = Shading.folder();
		try {
			Files.createDirectories(folder);
			Util.getPlatform().openPath(folder);
		} catch (IOException failure) {
			LoggerFactory.getLogger("Damascium").warn("Cannot create {}", folder, failure);
		}
	}
}
