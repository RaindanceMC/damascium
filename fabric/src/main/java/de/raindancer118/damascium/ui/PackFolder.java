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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The folder shader packs are put into, and who draws with them. */
final class PackFolder {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	/** Null as long as nobody can draw with a pack. */
	static ShaderPacks packs;

	/** Everything the page shows that can change without a click. */
	record State(List<String> names, String selected, String problem, boolean prepares) {}

	private PackFolder() {}

	/** @return null as long as nobody can draw with a pack */
	static State state() {
		return packs == null ? null
				: new State(List.copyOf(packs.packs()), packs.selected(), packs.problem(), Settings.get().prepareShaders);
	}

	static String label(String pack) {
		return pack.replaceFirst("(?i)\\.zip$", "");
	}

	/** @return how far its shaders are, an empty text for a pack that is not prepared */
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
		var free = freeName(name, folder);
		copy(pack, folder.resolve(free));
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

	/** @return the same name if there is no such file yet, otherwise with a number in front of the ending */
	private static String freeName(String name, Path folder) {
		var label = label(name);
		var ending = name.substring(label.length());
		var free = name;
		for (int i = 2; Files.exists(folder.resolve(free)); i++) {
			free = label + " " + i + ending;
		}
		return free;
	}

	private static void copy(Path pack, Path to) throws IOException {
		if (!Files.isDirectory(pack)) {
			Files.copy(pack, to);
			return;
		}
		try (var files = Files.walk(pack)) {
			for (var file : (Iterable<Path>) files::iterator) {
				Files.copy(file, to.resolve(pack.relativize(file).toString()));
			}
		}
	}

	/**
	 * Asks for a file in the window that the system has for that. It holds up whoever opens it, so it gets a thread of its own.
	 *
	 * @param isSaving false to choose a file that exists
	 * @param name that is suggested for a new file
	 * @param then runs on the render thread, and not at all if the player closes the window
	 */
	static void chooseFile(boolean isSaving, String name, Consumer<Path> then) {
		var title = Words.of(isSaving ? "option.savePack" : "option.loadPack");
		Thread.ofPlatform().daemon().name("Damascium file window").start(() -> {
			String chosen;
			try (var stack = MemoryStack.stackPush()) {
				var filter = stack.pointers(stack.UTF8("*.txt"));
				var start = Shading.folder().resolve(name).toString();
				chosen = isSaving ? TinyFileDialogs.tinyfd_saveFileDialog(title, start, filter, null)
						: TinyFileDialogs.tinyfd_openFileDialog(title, Shading.folder() + "/", filter, null, false);
			}
			if (chosen != null) {
				Minecraft.getInstance().execute(() -> then.accept(Path.of(chosen)));
			}
		});
	}

	/** Shows the folder in the file manager of the system. */
	static void openFolder() {
		var folder = Shading.folder();
		try {
			Files.createDirectories(folder);
			Util.getPlatform().openPath(folder);
		} catch (IOException failure) {
			LOG.warn("Cannot create {}", folder, failure);
		}
	}
}
