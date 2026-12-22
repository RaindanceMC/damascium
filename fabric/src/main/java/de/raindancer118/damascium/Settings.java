package de.raindancer118.damascium;

import de.raindancer118.damascium.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Everything that can be set and is not one of Minecraft's own options. Every public field is one line of the file. */
public final class Settings {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	private static final class Current {
		private static final Settings SETTINGS = new Settings(Platform.configFolder().resolve("damascium.properties"));
	}

	/** Off means Minecraft renders the terrain itself. */
	public boolean renderer = true;
	/** Whole parts of the mod, to find out which one gets in the way of another mod. Mixins read these two when the game starts. */
	public boolean batching = true;
	public boolean memory = true;
	public boolean loadingScreen = true;
	public boolean titleScreen = false;
	public boolean worldScreens = false;

	/** Compiles the programs of the shader pack while the game starts instead of when a world opens. */
	public boolean prepareShaders = false;

	// These make the picture worse. See Preset for the values that change nothing
	/** Share of the window's width and height a shader pack draws with, in percent. */
	public int shaderResolution = 100;
	/** Up to how many chunks away leaves keep their holes. */
	public int leafDistance = Preset.EVERYWHERE;
	/** Share of the distance up to which Minecraft draws mobs, items and chests, in percent. */
	public int nearbyThings = 100;
	/** Whether rain and snow can be seen. They fall either way. */
	public boolean rain = true;
	/** Minecraft's own option only goes down to fewer. */
	public boolean anyParticles = true;
	/** Item frames and paintings. */
	public boolean decorations = true;

	private final Path file;

	Settings(Path file) {
		this.file = file;
		load();
		// The file can be edited by hand
		shaderResolution = Math.clamp(shaderResolution, 50, 100);
		leafDistance = Math.clamp(leafDistance, 0, Preset.EVERYWHERE);
		nearbyThings = Math.clamp(nearbyThings, 25, 100);
	}

	public static Settings get() {
		return Current.SETTINGS;
	}

	private static Iterable<Field> fields() {
		return () -> java.util.Arrays.stream(Settings.class.getFields()).filter(field -> !Modifier.isStatic(field.getModifiers())).iterator();
	}

	private void load() {
		if (!Files.exists(file)) {
			return;
		}
		var stored = new Properties();
		try (var reader = Files.newBufferedReader(file)) {
			stored.load(reader);
		} catch (IOException | IllegalArgumentException failure) {
			LOG.warn("Cannot read {}, using the defaults", file, failure);
			return;
		}
		for (var field : fields()) {
			var text = stored.getProperty(field.getName());
			if (text == null) {
				continue;
			}
			try {
				if (field.getType() == boolean.class) {
					field.setBoolean(this, Boolean.parseBoolean(text.strip()));
				} else {
					field.setInt(this, Integer.parseInt(text.strip()));
				}
			} catch (NumberFormatException nonsense) {
				LOG.warn("{} is not a value for {}, using the default", text, field.getName());
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
	}

	public void save() {
		var text = new StringBuilder();
		for (var field : fields()) {
			try {
				text.append(field.getName()).append('=').append(field.get(this)).append('\n');
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}
}
