// How the screens are filled comes from Iris (OptionMenuContainer, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The settings screens of a pack. */
public final class Menu {
	/** What a place in a screen holds: nothing, the choice of the profile, a way into another screen, or an option. */
	public enum Kind {
		EMPTY, PROFILE, SCREEN, OPTION
	}

	/** @param name of the screen or the option */
	public record Entry(Kind kind, String name) {
		static final Entry EMPTY = new Entry(Kind.EMPTY, "");
	}

	/** @param entries from left to right, then from top to bottom */
	public record Screen(int columns, List<Entry> entries) {}

	/** Longer screens get a third column if the pack does not say how many it wants. */
	private static final int MOST_IN_TWO_COLUMNS = 18;

	/** By name, the main screen has an empty one. */
	public final Map<String, Screen> screens;
	/** Options that are set with a slider. */
	public final Set<String> sliders;

	/** Fills the screens the way the pack describes them. Options that it forgot stand where it wrote a "*". */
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
				} else if (!word.equals("<profile>")) {
					entries.add(entry(word, name, options, warnings));
				} else if (!properties.profiles.isEmpty()) {
					entries.add(new Entry(Kind.PROFILE, ""));
				}
			}
			int columns = entries.size() > MOST_IN_TWO_COLUMNS ? 3 : 2;
			screens.put(name, new Screen(properties.columns.getOrDefault(name, columns), List.copyOf(entries)));
		});
		this.screens = Map.copyOf(screens);
	}

	private static Entry entry(String word, String screen, Options options, Warnings warnings) {
		if (word.equals("<empty>")) {
			return Entry.EMPTY;
		}
		if (word.startsWith("[") && word.endsWith("]")) {
			return new Entry(Kind.SCREEN, word.substring(1, word.length() - 1));
		}
		if (options.get(word) != null) {
			return new Entry(Kind.OPTION, word);
		}
		warnings.add("Unknown option " + word + " in the settings screen" + (screen.isEmpty() ? "" : " " + screen));
		return Entry.EMPTY;
	}
}
