package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Gives every output of a fragment shader its number. Without one the driver may choose, and nobody knows where the colors go. */
final class OutputLocations {
	static final int MOST_OUTPUTS = 16;

	private final Set<Integer> used = new HashSet<>();

	private OutputLocations(List<Item> pack) {
		for (var item : pack) {
			if (item.isOutput() && of(item) >= 0) {
				reserve(of(item), item);
			}
		}
	}

	/** @return the items of a fragment shader, with a location for each output */
	static List<Item> assign(List<Item> pack) {
		var locations = new OutputLocations(pack);
		return pack.stream().map(locations::withLocation).toList();
	}

	/** An array needs one for each of its elements. */
	private void reserve(int location, Item item) {
		for (int i = 0; i < Math.max(1, item.arraySize()); i++) {
			used.add(location + i);
		}
	}

	/** The one that the source gives it, or -1. */
	static int of(Item item) {
		var qualifiers = item.qualifiers();
		for (int i = 0; i + 2 < qualifiers.size(); i++) {
			if (qualifiers.get(i).is("location")) {
				return index(qualifiers.get(i + 2));
			}
		}
		return -1;
	}

	/** The number in something like "3" or "3u", {@link #MOST_OUTPUTS} for one that no index can be. */
	static int index(Token token) {
		return index(token.text());
	}

	private static int index(String text) {
		try {
			return Integer.parseInt(text.endsWith("u") ? text.substring(0, text.length() - 1) : text);
		} catch (NumberFormatException broken) {
			return MOST_OUTPUTS;
		}
	}

	/** outColor3 gets 3, everything else the next one that is free. */
	private Item withLocation(Item item) {
		if (!item.isOutput() || of(item) >= 0) {
			return item;
		}
		String name = item.name();
		int digits = name.length();
		while (Lexer.isDigit(name.charAt(digits - 1))) {
			digits--;
		}
		int location = digits < name.length() ? index(name.substring(digits)) : 0;
		while (used.contains(location)) {
			location++;
		}
		reserve(location, item);
		var qualifiers = new ArrayList<>(Lexer.list("layout(location = " + location + ")"));
		qualifiers.addAll(item.qualifiers());
		return new Item(item.kind(), qualifiers, item.type(), name, item.rest());
	}
}
