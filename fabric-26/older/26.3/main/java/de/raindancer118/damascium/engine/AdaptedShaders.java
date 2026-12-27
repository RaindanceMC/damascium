package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.platform.GameFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Our shader for terrain and Minecraft's, fitted to each other. Until 26.2 Minecraft does not know our way to include files, finds out by
 * name what belongs together, and draws each section on its own: how far it has appeared is one number for all corners.
 */
public final class AdaptedShaders {
	private static final Pattern INCLUDE = Pattern.compile("#(?:include|moj_import) <minecraft:([a-z_]+\\.glsl)>");
	private static final Pattern OUR_INCLUDE = Pattern.compile("#include <damascium:([a-z_]+\\.glsl)>");
	private static final String SECTION = "uniform ChunkSection {";
	private static final String SHOWN = "\\bChunkVisibility\\b";

	private AdaptedShaders() {}

	static String read(String path) throws IOException {
		try (var file = path.startsWith("/assets/minecraft/") ? GameFiles.open(path.substring(1))
				: AdaptedShaders.class.getResourceAsStream(path)) {
			if (file == null) {
				throw new IOException(path + " is missing");
			}
			return new String(file.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	/** With everything it includes, each file once. */
	static String whole(String path) throws IOException {
		var text = new StringBuilder();
		var ours = ShaderTexts.withIncludes(OUR_INCLUDE.matcher(read(path)).replaceAll("#include \"include/$1\""));
		// There is no improved transparency yet
		var included = INCLUDE.matcher(ours.replace("#include <minecraft:oit.glsl>", ""));
		while (included.find()) {
			included.appendReplacement(text, "");
			text.append(
					ShaderIncludes.text(included.group(1).replace("terrainglobals", "chunksection")).replaceAll("(?m)^#version.*$", ""));
		}
		return included.appendTail(text).toString();
	}

	/** One of ours for something else than the terrain. */
	public static String ours(String file) {
		try {
			return byName(whole("/assets/damascium/shaders/" + file));
		} catch (IOException unreadable) {
			throw new UncheckedIOException(unreadable);
		}
	}

	private static String byName(String shader) {
		return shader.replaceAll("layout\\(location = \\d+\\) (flat )?(in|out)", "$1$2").replace("gl_VertexIndex", "gl_VertexID");
	}

	/** Every corner says how far its section has appeared. */
	public static String vertex() throws IOException {
		return byName(whole("/assets/damascium/shaders/core/terrain.vsh"));
	}

	/**
	 * @param minecrafts or the one of a resource pack.
	 * @return the same, only that it listens to the corners and knows the light of the {@link Mood}. null if it cannot
	 */
	public static String fragment(String minecrafts) {
		int section = minecrafts == null ? -1 : minecrafts.indexOf(SECTION);
		int end = section < 0 ? -1 : minecrafts.indexOf("};", section);
		if (end < 0) {
			return null;
		}
		end += 2;
		var listening = minecrafts.substring(0, end) + "\nin float chunkVisibility;\n"
				+ minecrafts.substring(end).replaceAll(SHOWN, "chunkVisibility");
		var steady = Game.PLAIN_SHADERS ? listening.replaceAll("(?m)^in ", "invariant in ") : listening;
		return AirEdit.fits(steady) ? byName(AirEdit.of(steady)) : steady;
	}
}
