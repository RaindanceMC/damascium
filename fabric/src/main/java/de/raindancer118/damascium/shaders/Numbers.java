package de.raindancer118.damascium.shaders;

import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The numbers in the finished code of a program.
 *
 * <p>For something like clamp(x, 0.0, 1) the drivers of NVIDIA cannot decide between numbers of single and of double precision, although
 * GLSL says that the single ones come first. With 0.0f they can.
 */
public final class Numbers {
	private static final Pattern WITHOUT_ENDING = Pattern
			.compile("(?<![\\w.])(?:\\d+\\.\\d*(?:[eE][+-]?\\d+)?|\\.\\d+(?:[eE][+-]?\\d+)?|\\d+[eE][+-]?\\d+)(?![\\w.])");

	private Numbers() {}

	/** The same code, but no number leaves open how precise it is. */
	public static Map<Stage, String> withEndings(Map<Stage, String> sources) {
		var all = new EnumMap<Stage, String>(sources);
		all.replaceAll((stage, source) -> withEndings(source));
		return all;
	}

	static String withEndings(String source) {
		return WITHOUT_ENDING.matcher(source).replaceAll("$0f");
	}
}
