package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Changes what the code of a pack reads from one of its textures. */
final class Lookups {
	private static final Set<String> FUNCTIONS = Set.of("texture2D", "texture2DLod", "texture", "textureLod", "texelFetch");

	private Lookups() {}

	/**
	 * @param most what the texture says at most from now on
	 * @return the same code if it does not read that texture
	 */
	static List<Token> atMost(List<Token> code, String sampler, String most) {
		var limited = new ArrayList<Token>(code.size() + 16);
		int copied = 0;
		for (int i = 0; i + 3 < code.size(); i++) {
			if (code.get(i + 2).is(sampler) && code.get(i + 1).is("(") && code.get(i + 3).is(",")
					&& FUNCTIONS.contains(code.get(i).text())) {
				int end = Item.close(code, i + 1) + 1;
				limited.addAll(code.subList(copied, i));
				limited.addAll(Lexer.list("min("));
				limited.addAll(code.subList(i, end));
				limited.addAll(Lexer.list(", " + most + ")"));
				copied = end;
				i = end - 1;
			}
		}
		if (copied == 0) {
			return code;
		}
		limited.addAll(code.subList(copied, code.size()));
		return limited;
	}
}
