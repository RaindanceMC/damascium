package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The proofs name the code that relies on them. A name that is gone from the code would leave them hanging in the air. */
class DocsTest {
	private static final Pattern MEMBER = Pattern.compile("`([A-Z]\\w+)\\.(\\w+)[^`]*`");
	private static final Pattern TEST = Pattern.compile("`([A-Z]\\w+Test)`");

	/** @return the text of each class by its name */
	private static Map<String, String> sources() throws IOException {
		var sources = new HashMap<String, String>();
		for (var root : List.of("src/main/java", "src/test/java", "src/bench/java", "../neoforge/src", "../fabric-26/src", "../fabric-26/older",
				"../neoforge-26/src", "../neoforge-26/older")) {
			if (Files.isDirectory(Path.of(root))) {
				try (var files = Files.walk(Path.of(root))) {
					for (var file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
						String name = file.getFileName().toString().replace(".java", "");
						sources.merge(name, Files.readString(file), String::concat);
					}
				}
			}
		}
		return sources;
	}

	private static List<Path> docs() throws IOException {
		try (var files = Files.walk(Path.of("../docs"))) {
			return files.filter(path -> path.toString().endsWith(".md")).toList();
		}
	}

	@Test
	void everythingTheProofsNameIsThere() throws IOException {
		var sources = sources();
		var missing = new TreeSet<String>();
		int found = 0;
		for (var doc : docs()) {
			String text = Files.readString(doc);
			for (var member = MEMBER.matcher(text); member.find();) {
				String source = sources.get(member.group(1));
				if (source != null) {
					found++;
					if (!Pattern.compile("\\b" + member.group(2) + "\\b").matcher(source).find()) {
						missing.add(doc.getFileName() + ": " + member.group(1) + "." + member.group(2));
					}
				}
			}
			for (var test = TEST.matcher(text); test.find();) {
				if (!sources.containsKey(test.group(1))) {
					missing.add(doc.getFileName() + ": " + test.group(1));
				}
			}
		}
		assertEquals(new TreeSet<>(), missing);
		assertTrue(found > 50, "the proofs name next to nothing: " + found);
	}
}
