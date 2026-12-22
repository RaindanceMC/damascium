package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The presets of a pack, like LOW and HIGH */
public final class Profiles {
	/**
	 * @param values of the options that belong to it
	 * @param disabled programs that do not run with it, named like "world0/composite"
	 */
	public record Profile(String name, Map<String, String> values, List<String> disabled) {
	}

	private final List<Profile> profiles = new ArrayList<>();

	/** @param words what stands behind each "profile.NAME=" */
	Profiles(Map<String, List<String>> words, Options options, Warnings warnings) {
		for (var name : words.keySet()) {
			var values = new LinkedHashMap<String, String>();
			var disabled = new ArrayList<String>();
			read(name, words, options, warnings, new ArrayList<>(), values, disabled);
			profiles.add(new Profile(name, values, disabled));
		}
	}

	private static void read(String name, Map<String, List<String>> words, Options options, Warnings warnings, List<String> open,
							 Map<String, String> values, List<String> disabled) {
		if (open.contains(name)) {
			throw new PackException("The profiles include each other in a circle: " + String.join(" -> ", open) + " -> " + name);
		}
		if (!words.containsKey(name)) {
			warnings.add("There is no profile " + name + ", but " + open.getLast() + " wants it");
			return;
		}
		open.add(name);
		for (var word : words.get(name)) {
			int split = word.indexOf('=') >= 0 ? word.indexOf('=') : word.indexOf(':');
			var option = options.get(word);
			if (word.startsWith("!program.")) {
				disabled.add(word.substring(9));
			} else if (word.startsWith("profile.")) {
				read(word.substring(8), words, options, warnings, open, values, disabled);
			} else if (word.startsWith("!")) {
				values.put(word.substring(1), "false");
			} else if (split >= 0) {
				values.put(word.substring(0, split), word.substring(split + 1));
			} else if (option != null && option.toggle()) {
				values.put(word, "true");
			} else {
				warnings.add("Unknown option " + word + " in profile " + name);
			}
		}
		open.removeLast();
	}

	/** In the order in which the player goes through them */
	public List<Profile> all() {
		return List.copyOf(profiles);
	}

	/** The one with the most settings of all that fit to the options, or null if the player went his own way */
	public Profile current(Options options) {
		return profiles.stream().filter(profile -> fits(profile, options)).max(Comparator.comparingInt(profile -> profile.values.size())).orElse(null);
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
