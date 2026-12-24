package de.raindancer118.damascium.shaders;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** How the names of a pack read in the translation. Those that mean something in newer versions of GLSL get another one. */
final class Names {
	private static final String RENAMED = "iris_renamed_";

	private final Set<String> functions = new HashSet<>();
	private final Map<String, String> variables = new HashMap<>();

	/** @param pack everything that the pack declares in the stage */
	Names(List<Item> pack, String place) {
		for (var item : pack) {
			if (item.name() != null && item.name().startsWith("iris_")) {
				throw new PackException(item.name() + " in " + place + " is a name that only the loader may use");
			}
			if (item.isFunction()) {
				functions.add(item.name());
			} else if (item.kind() == Item.Kind.VARIABLE && item.typeName().contains("sampler")
					&& (item.name().equals("texture") || item.name().equals("gcolor"))) {
				variables.put(item.name(), "gtexture");
			}
		}
	}

	/** Whether the pack has a function with this name itself. */
	boolean isFunction(String name) {
		return functions.contains(name);
	}

	void renameVariable(String name, String other) {
		variables.put(name, other);
	}

	String ofVariable(String name) {
		String other = variables.get(name);
		return other == null ? ofMember(name) : other;
	}

	/** For what stands behind a dot. */
	static String ofMember(String name) {
		return Legacy.isReserved(name) ? RENAMED + name : name;
	}

	String ofFunction(String name) {
		return isFunction(name) && (Legacy.isModernFunction(name) || Legacy.isReserved(name)) ? RENAMED + name : name;
	}
}
