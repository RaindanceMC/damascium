package de.raindancer118.damascium.shaders;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds the names under which the vertex shader of a pack hands on the color of a corner, for {@link Inputs#tint}. */
final class CornerColors {
	private static final Set<String> COLORS = Set.of("gl_Color", "vaColor");
	private static final Set<String> WITHOUT_ALPHA = Set.of("rgb", "rgba", "xyz", "xyzw");
	private static final Set<String> ONLY_ALPHA = Set.of("a", "w");

	private CornerColors() {}

	/** @return everything that some statement sets to the color, or to something made from it */
	static Set<String> in(List<Token> code) {
		var names = new HashSet<String>();
		int start = 0;
		for (int i = 0; i < code.size(); i++) {
			var token = code.get(i);
			if (token.is(";") || token.is("{") || token.is("}")) {
				start = i + 1;
			} else if (COLORS.contains(token.text()) && !isPart(code, i, ONLY_ALPHA)) {
				int equals = start + (isPart(code, start, WITHOUT_ALPHA) ? 3 : 1);
				if (equals < i && (code.get(equals).is("=") || code.get(equals).is("*="))) {
					names.add(code.get(start).text());
				}
			}
		}
		return names;
	}

	/** @return whether one of these stands behind the name, after a dot */
	private static boolean isPart(List<Token> code, int name, Set<String> parts) {
		return name + 2 < code.size() && code.get(name + 1).is(".") && parts.contains(code.get(name + 2).text());
	}
}
