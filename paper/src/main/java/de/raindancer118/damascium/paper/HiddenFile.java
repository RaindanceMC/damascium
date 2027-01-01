package de.raindancer118.damascium.paper;

import de.raindancer118.damascium.WholeFile;
import de.raindancer118.damascium.horizon.HiddenPlaces;
import de.raindancer118.damascium.horizon.HiddenPlaces.Place;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** The hidden places of all worlds. They have a file of their own, so that no command ever writes into that of the owner. */
final class HiddenFile {
	private final Path file;
	/** By the key of the world. */
	private final Map<String, List<Place>> places = new TreeMap<>();

	/** @throws IOException also if only a part of it makes no sense, since nobody would know what should have been hidden */
	HiddenFile(Path file) throws IOException {
		this.file = file;
		if (!Files.exists(file)) {
			return;
		}
		var yaml = new YamlConfiguration();
		try {
			yaml.loadFromString(Files.readString(file));
			for (var world : yaml.getKeys(false)) {
				if (!yaml.isList(world)) {
					throw new InvalidConfigurationException(world + " has no list");
				}
				var all = new ArrayList<Place>();
				for (var place : yaml.getList(world)) {
					all.add(place(place));
				}
				places.put(world, all);
			}
		} catch (InvalidConfigurationException | RuntimeException broken) {
			throw new IOException(file + " cannot be read", broken);
		}
	}

	private static Place place(Object from) throws InvalidConfigurationException {
		if (from instanceof Map<?, ?> place && place.get("name") instanceof String name && place.get("x") instanceof Integer x
				&& place.get("z") instanceof Integer z && place.get("radius") instanceof Integer radius) {
			return new Place(name, x, z, radius);
		}
		throw new InvalidConfigurationException(from + " is not a place");
	}

	HiddenPlaces of(String world) {
		return new HiddenPlaces(places.getOrDefault(world, List.of()));
	}

	/** Takes the place of the one with the same name. */
	void add(String world, Place place) throws IOException {
		var all = places.computeIfAbsent(world, any -> new ArrayList<>());
		all.removeIf(other -> other.name().equals(place.name()));
		all.add(place);
		store();
	}

	/** @return whether there was one */
	boolean remove(String world, String name) throws IOException {
		boolean wasThere = places.getOrDefault(world, new ArrayList<>()).removeIf(place -> place.name().equals(name));
		if (wasThere) {
			store();
		}
		return wasThere;
	}

	private void store() throws IOException {
		var yaml = new YamlConfiguration();
		places.forEach((world, all) -> yaml.set(world, all.stream()
				.map(place -> Map.of("name", place.name(), "x", place.x(), "z", place.z(), "radius", place.radius())).toList()));
		WholeFile.write(file, yaml.saveToString().getBytes(StandardCharsets.UTF_8));
	}
}
