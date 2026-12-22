// How the screens are filled comes from Iris (OptionMenuContainer, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The settings screens of a pack */
public final class Menu {
	public enum Kind { EMPTY, PROFILE, SCREEN, OPTION }

	/** @param name of the screen or the option */
	public record Entry(Kind kind, String name) {
		static final Entry EMPTY = new Entry(Kind.EMPTY, "");
	}

	public record Screen(int columns, List<Entry> entries) {
	}

	/** By name, the main screen has an empty one. */
	public final Map<String, Screen> screens;
	/** Options that are set with a slider */
	public final Set<String> sliders;

	Menu(PackProperties properties, Options options, Warnings warnings) {
		sliders = Set.copyOf(properties.sliders);
		var words = new LinkedHashMap<>(properties.screens);
		words.putIfAbsent("", List.of("*"));
		var unused = new LinkedHashSet<String>();
		options.all().forEach(option -> unused.add(option.name()));
		words.values().forEach(unused::removeAll);
		var screens = new LinkedHashMap<String, Screen>();
		words.forEach((name, list) -> {
			var entries = new ArrayList<Entry>();
			for (var word : list) {
				if (word.equals("*")) {
					// Everything that has no place anywhere else, but only once
					unused.forEach(option -> entries.add(new Entry(Kind.OPTION, option)));
					unused.clear();
				} else if (word.equals("<empty>")) {
					entries.add(Entry.EMPTY);
				} else if (word.equals("<profile>")) {
					if (!properties.profiles.isEmpty()) {
						entries.add(new Entry(Kind.PROFILE, ""));
					}
				} else if (word.startsWith("[") && word.endsWith("]")) {
					entries.add(new Entry(Kind.SCREEN, word.substring(1, word.length() - 1)));
				} else if (options.get(word) != null) {
					entries.add(new Entry(Kind.OPTION, word));
				} else {
					warnings.add("Unknown option " + word + " in the settings screen" + (name.isEmpty() ? "" : " " + name));
					entries.add(Entry.EMPTY);
				}
			}
			screens.put(name, new Screen(properties.columns.getOrDefault(name, entries.size() > 18 ? 3 : 2), List.copyOf(entries)));
		});
		this.screens = Map.copyOf(screens);
	}
}
