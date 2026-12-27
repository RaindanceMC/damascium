package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.WholeFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/**
 * A list on disk for each pack of the programs that it needs in each dimension. To find out their names, the whole pack has to be
 * translated, and with the list that is only done once.
 */
final class Prepared {
	private static final String DIMENSION = "> ";

	private Prepared() {}

	/** The file with the list. Packs may have names that are longer than a file with something added to them can have. */
	static String list(String pack) {
		return "prepared-" + UUID.nameUUIDFromBytes(pack.getBytes(StandardCharsets.UTF_8)) + ".txt";
	}

	/**
	 * @param state changes with everything that the programs depend on
	 * @return the files of all programs, or null if the list is for something else or one of them is gone
	 */
	static Collection<String> read(Path folder, String pack, String state) throws IOException {
		var lines = lines(folder, pack);
		if (lines.isEmpty() || !lines.getFirst().equals(state)) {
			return null;
		}
		var files = new TreeSet<String>();
		byDimension(lines).values().forEach(files::addAll);
		return files.stream().allMatch(file -> Files.exists(folder.resolve(file))) ? files : null;
	}

	/** @return the files of the programs that the pack needed when the list was written, empty without one. They may be others by now. */
	static List<String> guess(Path folder, String pack, String dimension) {
		try {
			return byDimension(lines(folder, pack)).getOrDefault(dimension, List.of());
		} catch (IOException broken) {
			return List.of();
		}
	}

	private static List<String> lines(Path folder, String pack) throws IOException {
		var list = folder.resolve(list(pack));
		return Files.exists(list) ? Files.readAllLines(list) : List.of();
	}

	/** @param lines the state of the pack, then the files of each dimension behind its name */
	private static Map<String, List<String>> byDimension(List<String> lines) {
		var files = new LinkedHashMap<String, List<String>>();
		List<String> current = null;
		for (var line : lines.subList(Math.min(1, lines.size()), lines.size())) {
			if (line.startsWith(DIMENSION)) {
				current = files.computeIfAbsent(line.substring(DIMENSION.length()), any -> new ArrayList<>());
			} else if (current != null) {
				current.add(line);
			}
		}
		return files;
	}

	static void write(Path folder, String pack, String state, Map<String, ? extends Collection<String>> files) throws IOException {
		var lines = new ArrayList<String>();
		lines.add(state);
		files.forEach((dimension, names) -> {
			lines.add(DIMENSION + dimension);
			lines.addAll(names);
		});
		WholeFile.write(folder.resolve(list(pack)), String.join("\n", lines));
	}
}
