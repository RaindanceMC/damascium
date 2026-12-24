package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The reference compiler of Khronos, to see that shaders are valid without a graphics card. */
public final class Glslang {
	public static final Path PATH = Path.of("/usr/bin/glslangValidator");
	private static final Map<Stage, String> ENDINGS = Map.of(Stage.VERTEX, "vert", Stage.CONTROL, "tesc", Stage.EVALUATION, "tese",
			Stage.GEOMETRY, "geom", Stage.FRAGMENT, "frag", Stage.COMPUTE, "comp");

	private Glslang() {}

	/**
	 * Compiles and links.
	 * @return what is wrong, or null
	 */
	public static String check(Path folder, Shader shader) throws IOException, InterruptedException {
		return check(folder,
				shader.sources.entrySet().stream().collect(Collectors.toMap(source -> ENDINGS.get(source.getKey()), Map.Entry::getValue)));
	}

	/** @param sources by the ending the compiler knows their stage by */
	public static String check(Path folder, Map<String, String> sources) throws IOException, InterruptedException {
		var command = new ArrayList<>(List.of(PATH.toString(), "-l"));
		for (var source : sources.entrySet()) {
			var file = folder.resolve("shader." + source.getKey());
			Files.writeString(file, source.getValue());
			command.add(file.toString());
		}
		var log = folder.resolve("log.txt");
		int result = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start().waitFor();
		if (result == 0) {
			return null;
		}
		var lines = Files.readAllLines(log).stream().filter(line -> line.contains("ERROR")).limit(3).toList();
		return lines + " " + excerpt(folder, lines);
	}

	/** What is left once the conditions are decided. */
	public static String preprocess(Path folder, String ending, String source) throws IOException, InterruptedException {
		var file = folder.resolve("shader." + ending);
		Files.writeString(file, source);
		var out = folder.resolve("preprocessed.txt");
		new ProcessBuilder(PATH.toString(), "-E", file.toString()).redirectErrorStream(true).redirectOutput(out.toFile()).start().waitFor();
		return Files.readString(out);
	}

	/** The line of the source that the first error is about. */
	private static String excerpt(Path folder, List<String> errors) throws IOException {
		var parts = errors.isEmpty() ? new String[0] : errors.getFirst().split(":");
		if (parts.length < 3 || !parts[2].strip().matches("\\d+")) {
			return "";
		}
		var lines = Files
				.readAllLines(Path.of(parts[1].strip().startsWith("/") ? parts[1].strip() : folder.resolve(parts[1].strip()).toString()));
		return lines.get(Math.max(0, Math.min(lines.size(), Integer.parseInt(parts[2].strip())) - 1));
	}
}
