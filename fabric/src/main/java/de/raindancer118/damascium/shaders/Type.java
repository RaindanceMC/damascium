package de.raindancer118.damascium.shaders;

import java.util.List;

/** Numbers and vectors of GLSL, to bring a value into the type that a pack wants it to have. */
record Type(String base, int size) {
	private static final List<String> PREFIXES = List.of("ivec", "uvec", "bvec", "dvec", "vec");
	private static final List<String> BASES = List.of("int", "uint", "bool", "double", "float");

	/** Or null for matrices, samplers and structs. */
	static Type of(String name) {
		if (BASES.contains(name)) {
			return new Type(name, 1);
		}
		for (int i = 0; i < PREFIXES.size(); i++) {
			if (name.length() == PREFIXES.get(i).length() + 1 && name.startsWith(PREFIXES.get(i))) {
				int size = name.charAt(name.length() - 1) - '0';
				return size < 2 || size > 4 ? null : new Type(BASES.get(i), size);
			}
		}
		return null;
	}

	/** Such varyings cannot be blended between the corners of a triangle. */
	static boolean isFlat(String name) {
		var type = of(name);
		return type != null && !type.base.equals("float");
	}

	/** Like OpenGL fills up attributes: missing parts are 0, the fourth is 1. */
	static String convert(String expression, String from, String to) {
		if (from.equals(to)) {
			return expression;
		}
		var source = of(from);
		var target = of(to);
		if (source == null || target == null) {
			return to + "(" + expression + ")";
		}
		var text = new StringBuilder(to).append('(').append(expression);
		for (int i = source.size; i < target.size; i++) {
			text.append(i == 3 ? ", 1" : ", 0");
		}
		return text.append(')').toString();
	}

	/** What an attribute is that nobody gives. */
	static String nothing(String type) {
		return of(type) == null ? type + "(0)" : convert("0", "int", type);
	}
}
