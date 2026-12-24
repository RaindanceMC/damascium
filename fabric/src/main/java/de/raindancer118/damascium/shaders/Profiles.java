package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The presets of a pack, like LOW and HIGH. */
public final class Profiles {
	/**
	 * @param values of the options that belong to it
	 * @param disabled programs that do not run with it, named like "world0/composite"
	 */
	public record Profile(String name, Map<String, String> values, List<String> disabled) {}

	private final List<Profile> profiles = new ArrayList<>();

	/** @param words what stands behind each "profile.NAME=" */
	Profiles(Map<String, List<String>> words, Options options, Warnings warnings) {
		for (var name : words.keySet()) {
			var reader = new Reader(words, options, warnings);
			reader.read(name);
			profiles.add(new Profile(name, reader.values, reader.disabled));
		}
	}

	/** Collects what belongs to one profile, also from the ones that it includes. */
	private static final class Reader {
		private static final String DISABLED = "!program.";
		private static final String INCLUDED = "profile.";

		private final Map<String, List<String>> words;
		private final Options options;
		private final Warnings warnings;
		private final List<String> open = new ArrayList<>();
		private final Map<String, String> values = new LinkedHashMap<>();
		private final List<String> disabled = new ArrayList<>();

		Reader(Map<String, List<String>> words, Options options, Warnings warnings) {
			this.words = words;
			this.options = options;
			this.warnings = warnings;
		}

		void read(String name) {
			if (open.contains(name)) {
				throw new PackException("The profiles include each other in a circle: " + String.join(" -> ", open) + " -> " + name);
			}
			if (!words.containsKey(name)) {
				warnings.add("There is no profile " + name + ", but " + open.getLast() + " wants it");
				return;
			}
			open.add(name);
			for (var word : words.get(name)) {
				if (!add(word)) {
					warnings.add("Unknown option " + word + " in profile " + name);
				}
			}
			open.removeLast();
		}

		/** @return false for an option that does not exist */
		private boolean add(String word) {
			int split = word.indexOf('=') >= 0 ? word.indexOf('=') : word.indexOf(':');
			var option = options.get(word);
			if (word.startsWith(DISABLED)) {
				disabled.add(word.substring(DISABLED.length()));
			} else if (word.startsWith(INCLUDED)) {
				read(word.substring(INCLUDED.length()));
			} else if (word.startsWith("!")) {
				values.put(word.substring(1), "false");
			} else if (split >= 0) {
				values.put(word.substring(0, split), word.substring(split + 1));
			} else if (option != null && option.toggle()) {
				values.put(word, "true");
			} else {
				return false;
			}
			return true;
		}
	}

	/** In the order in which the player goes through them. */
	public List<Profile> all() {
		return List.copyOf(profiles);
	}

	/** The one with the most settings of all that fit to the options, or null if the player went his own way. */
	public Profile current(Options options) {
		return profiles.stream().filter(profile -> fits(profile, options)).max(Comparator.comparingInt(profile -> profile.values.size()))
				.orElse(null);
	}

	private static boolean fits(Profile profile, Options options) {
		for (var entry : profile.values.entrySet()) {
			String value = options.value(entry.getKey());
			if (value != null && !value.equals(entry.getValue())) {
				return false;
			}
		}
		return true;
	}
}
