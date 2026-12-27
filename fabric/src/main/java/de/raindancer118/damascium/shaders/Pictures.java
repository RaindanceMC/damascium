package de.raindancer118.damascium.shaders;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** The pictures that programs of a pack draw into while others look at them, by the names of their samplers and images. */
public final class Pictures {
	/** Everything that the terrain is drawn into, from the first depth to the last color. */
	public static final Pattern ANY_DEPTH = Pattern.compile("(g|dh)?depthtex\\d*", Pattern.CASE_INSENSITIVE);
	/** That of far terrain. The second one is a copy of it that is made afterwards, and the ones of Minecraft wait meanwhile. */
	public static final Pattern FAR_DEPTH = Pattern.compile("dhDepthTex0?");
	private static final Pattern COLOR = Pattern.compile("color(?:tex|img)(\\d+)");

	private Pictures() {}

	/** Whether a program may draw into it. */
	static boolean isOne(String name) {
		return color(name) >= 0 || ANY_DEPTH.matcher(name).matches();
	}

	/** @return the number of the color buffer, -1 if it is none */
	private static int color(String name) {
		int old = PackProperties.OLD_COLORS.indexOf(name);
		var numbered = COLOR.matcher(name);
		return old < 0 && numbered.matches() ? Integer.parseInt(numbered.group(1)) : old;
	}

	/**
	 * Says for a name whether its picture is another one after these programs.
	 *
	 * @param depths the names of those that they draw their depth into
	 * @param programs null for one that the pack does not have
	 */
	public static Predicate<String> changedBy(Pattern depths, Stream<Program> programs) {
		Set<Integer> colors = programs.filter(Objects::nonNull).flatMapToInt(program -> Arrays.stream(program.drawBuffers))
				.collect(HashSet::new, Set::add, Set::addAll);
		return name -> depths.matcher(name).matches() || colors.contains(color(name));
	}
}
