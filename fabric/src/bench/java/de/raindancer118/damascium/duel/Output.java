package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SystemReport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** The folder that -Dduel.out names. */
final class Output {
	static final Path FOLDER = Path.of(System.getProperty("duel.out", "duel-out"));

	private Output() {}

	/** @param key like hills/rd16, which becomes part of the name of a file */
	static Path file(String key, String ending) {
		return FOLDER.resolve(key.replace('/', '-') + ending);
	}

	static void write(Path file, List<String> lines) {
		try {
			Files.createDirectories(FOLDER);
			Files.write(file, lines);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	/** Prints what a crash report would say about us. */
	static void report(SystemReport filled) {
		filled.toLineSeparatedString().lines().filter(row -> row.startsWith("Damascium")).forEach(row -> System.out.println("DUEL " + row));
	}

	static void screenshot(String name) {
		try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
			Files.createDirectories(FOLDER);
			image.writeToFile(FOLDER.resolve(name + ".png"));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
