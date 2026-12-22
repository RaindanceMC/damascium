package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.Util;
import org.slf4j.LoggerFactory;

/** The folder shader packs are put into, and who draws with them. */
final class PackFolder {
	/** null until somebody can */
	static ShaderPacks packs;

	/** Everything the page shows that can change without a click. */
	record State(List<String> names, String selected, String problem) {
	}

	private PackFolder() {
	}

	static State state() {
		return packs == null ? null : new State(List.copyOf(packs.packs()), packs.selected(), packs.problem());
	}

	static String label(String pack) {
		return pack.replaceFirst("(?i)\\.zip$", "");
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
