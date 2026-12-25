package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where shader packs, their options and what we remember about them are on disk.
 *
 * <p>The name of the chosen pack stands in config/damascium-shaders.properties. Who comes from Iris and has no such file yet keeps the pack
 * chosen there. The options of a pack are in a .txt next to it, just like in Iris and OptiFine.
 */
final class PackConfig {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** The chosen pack. Iris calls it the same in its own file, and there is a system property for it. */
	static final String SELECTED = "shaderPack";
	/** The pack before there was none. */
	static final String LAST = "lastShaderPack";
	/** The dimension that the chosen pack was last seen in, the next start makes it ready for this one. */
	static final String DIMENSION = "lastDimension";
	/** Packs that are prepared as well. */
	private static final String PREPARED = "prepare";
	/** The pack that comes with the mod. */
	static final String OWN = "Damascium";
	/** Between names, no file can have it in its own. */
	private static final String SEPARATOR = "/";

	private PackConfig() {}

	/** Where the packs are. */
	static Path folder() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("shaderpacks");
	}

	/** Where a pack is. Ours lies in the jar, unless there is a folder with the same name. */
	static Path place(String pack) {
		var file = folder().resolve(pack);
		return pack.equals(OWN) && !Files.exists(file) ? Platform.resource("damascium/shaderpack") : file;
	}

	/** Where finished programs are kept. */
	static Path cache() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve(".cache/damascium-shaders");
	}

	/** Where the options of a pack are. */
	static Path options(String pack) {
		return folder().resolve(pack + ".txt");
	}

	private static Path notes() {
		return Platform.configFolder().resolve("damascium-shaders.properties");
	}

	/** @return the pack that was chosen when the game ended, an empty text for none */
	static String selected() {
		if (Files.exists(notes())) {
			return note(SELECTED, "");
		}
		var iris = read(Platform.configFolder().resolve("iris.properties"));
		return "true".equals(iris.get("enableShaders")) ? iris.getOrDefault(SELECTED, "") : "";
	}

	/** Packs that the player wants to have prepared besides the chosen one. */
	static Set<String> prepared() {
		var names = note(PREPARED, "");
		return names.isEmpty() ? Set.of() : new LinkedHashSet<>(List.of(names.split(SEPARATOR)));
	}

	static void keepPrepared(String selected, Set<String> packs) {
		keep(selected, PREPARED, String.join(SEPARATOR, packs));
	}

	static String note(String key, String otherwise) {
		return read(notes()).getOrDefault(key, otherwise);
	}

	/**
	 * Changes one of the notes.
	 * @param selected the chosen pack, which is always written as well. Without it we would ask Iris the next time.
	 */
	static void keep(String selected, String key, String value) {
		var notes = new TreeMap<>(read(notes()));
		notes.put(SELECTED, selected);
		notes.put(key, value);
		write(notes(), notes);
	}

	private static Map<String, String> read(Path file) {
		var values = new HashMap<String, String>();
		if (Files.exists(file)) {
			var stored = new Properties();
			try (var reader = Files.newBufferedReader(file)) {
				stored.load(reader);
			} catch (IOException | IllegalArgumentException broken) {
				LOG.warn("Cannot read {}", file, broken);
			}
			stored.stringPropertyNames().forEach(name -> values.put(name, stored.getProperty(name).trim()));
		}
		return values;
	}

	static void write(Path file, Map<String, String> values) {
		var text = new StringBuilder();
		values.forEach((name, value) -> text.append(name).append('=').append(value).append('\n'));
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException broken) {
			LOG.warn("Cannot write {}", file, broken);
		}
	}
}
