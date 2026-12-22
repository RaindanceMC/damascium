package de.raindancer118.damascium.shading;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A list on disk of the programs that a pack needs. To find out their names, the whole pack has to be translated, and with the list
 * that is only done once.
 */
final class Prepared {
	private static final String NAME = "prepared.txt";

	private Prepared() {
	}

	/**
	 * @param state changes with everything that the programs depend on
	 * @return the files of all programs, or null if the list is for something else or one of them is gone
	 */
	static List<String> read(Path folder, String state) throws IOException {
		var list = folder.resolve(NAME);
		if (!Files.exists(list)) {
			return null;
		}
		var lines = Files.readAllLines(list);
		if (lines.isEmpty() || !lines.getFirst().equals(state)) {
			return null;
		}
		var files = lines.subList(1, lines.size());
		return files.stream().allMatch(file -> Files.exists(folder.resolve(file))) ? files : null;
	}

	static void write(Path folder, String state, Collection<String> files) throws IOException {
		var lines = new ArrayList<String>();
		lines.add(state);
		lines.addAll(files);
		Files.createDirectories(folder);
		Files.write(folder.resolve(NAME), lines);
	}
}
