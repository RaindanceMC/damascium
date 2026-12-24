package de.raindancer118.damascium.bench;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

/** Swaps pieces of the pack's shaders to find out what they cost. Patch file lines: id ||| program regex ||| find regex ||| replacement. */
public final class ShaderLab {
	private static final String FILE = System.getProperty("damascium.bench.patches");
	private static final String DUMP = System.getProperty("damascium.bench.dump");
	/** Comma separated patch ids. */
	public static String active = "";

	private ShaderLab() {}

	public static Map<PatchShaderType, String> edit(String name, Map<PatchShaderType, String> shaders) {
		if (shaders == null) {
			return null;
		}
		try {
			if (DUMP != null) {
				Files.createDirectories(Path.of(DUMP));
				for (var entry : shaders.entrySet()) {
					if (entry.getValue() != null) {
						Files.writeString(Path.of(DUMP, name.replaceAll("[^A-Za-z0-9_-]", "_") + "." + entry.getKey().name().toLowerCase()),
								entry.getValue());
					}
				}
			}
			var result = shaders;
			if (FILE != null && !active.isEmpty()) {
				for (var line : Files.readAllLines(Path.of(FILE))) {
					var part = line.split(" \\|\\|\\| ", -1);
					if (part.length < 4 || !Set.of(active.split(",")).contains(part[0]) || !name.matches(part[1])) {
						continue;
					}
					var source = result.get(PatchShaderType.FRAGMENT);
					var matcher = Pattern.compile(part[2]).matcher(source);
					boolean found = matcher.find();
					System.out.println("BENCH patch " + part[0] + " in " + name + (found ? "" : ": NOT FOUND"));
					result = new EnumMap<>(result);
					result.put(PatchShaderType.FRAGMENT, matcher.replaceAll(part[3].replace("\\n", "\n")));
				}
			}
			return result;
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
