package de.raindancer118.damascium.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Our own shaders as the compiler wants them, except for the version. */
final class ShaderTexts {
	private static final Pattern INCLUDE = Pattern.compile("#include \"(.+)\"");

	private ShaderTexts() {}

	static String read(String file) {
		try (var stream = ShaderTexts.class.getResourceAsStream("/assets/damascium/shaders/" + file)) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException failure) {
			throw new IllegalStateException("Cannot read " + file, failure);
		}
	}

	/** With everything it includes. */
	static String whole(String file, String... defines) {
		var text = new StringBuilder();
		for (var define : defines) {
			text.append("#define ").append(define).append('\n');
		}
		return text.append(withIncludes(read(file))).toString();
	}

	/** @return the text with what it includes in its place */
	static String withIncludes(String text) {
		return INCLUDE.matcher(text).replaceAll(match -> Matcher.quoteReplacement(withIncludes(read(match.group(1)))));
	}
}
