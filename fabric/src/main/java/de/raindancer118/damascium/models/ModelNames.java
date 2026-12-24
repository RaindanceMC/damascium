package de.raindancer118.damascium.models;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelLayerLocation;

/** What packs call Minecraft's models and their parts, see models.txt. */
final class ModelNames {
	/**
	 * A part of Minecraft's model. Paths have a slash between parent and child, and the whole model is at an empty one.
	 *
	 * @param content the part that carries the cubes, usually the same
	 * @param others what else belongs to it and is not below it
	 */
	record Where(String path, String content, List<String> others) {}

	/**
	 * @param names of the model, the first one that a pack has counts
	 * @param parts by their name in packs
	 */
	record Model(List<String> names, Map<String, Where> parts) {}

	private static final String FILE = "/damascium/models.txt";

	/** Only read once somebody asks. */
	private static final class All {
		private static final Map<String, Model> MODELS = read();
	}

	private ModelNames() {}

	/** @return by the {@link #key} of their layer */
	static Map<String, Model> all() {
		return All.MODELS;
	}

	/**
	 * @param forBlock whether a block is drawn with it, which can have a name of its own
	 * @return null if it has no name in packs
	 */
	static Model of(ModelLayerLocation layer, boolean forBlock) {
		if (!layer.getModel().getNamespace().equals("minecraft")) {
			return null;
		}
		var key = key(layer);
		var ofBlock = forBlock ? All.MODELS.get(key + "@block") : null;
		return ofBlock != null ? ofBlock : All.MODELS.get(key);
	}

	static String key(ModelLayerLocation layer) {
		return layer.getModel().getPath() + (layer.getLayer().equals("main") ? "" : "#" + layer.getLayer());
	}

	private static Map<String, Model> read() {
		var lists = new HashMap<String, String>();
		var models = new LinkedHashMap<String, Model>();
		try (var reader = new BufferedReader(
				new InputStreamReader(ModelNames.class.getResourceAsStream(FILE), StandardCharsets.UTF_8))) {
			for (var line : reader.lines().filter(line -> !line.isBlank() && !line.startsWith("#")).toList()) {
				if (line.startsWith("@")) {
					int space = line.indexOf(' ');
					lists.put(line.substring(0, space), line.substring(space + 1));
					continue;
				}
				var sides = line.split(" : ", 2);
				var left = sides[0].split(" = ");
				var names = List.of(left[0].split("<"));
				var parts = new LinkedHashMap<String, Where>();
				parts.put("root", new Where("", "", List.of()));
				add(sides[1], lists, parts);
				models.put(left.length > 1 ? left[1] : names.getFirst(), new Model(names, parts));
			}
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
		return models;
	}

	/** @param text the parts of a model or of a list, as in models.txt */
	private static void add(String text, Map<String, String> lists, Map<String, Where> parts) {
		for (var word : text.split(" ")) {
			if (word.startsWith("@")) {
				add(lists.get(word), lists, parts);
				continue;
			}
			int equals = word.indexOf('=');
			var others = new ArrayList<>(List.of(word.substring(equals + 1).split("\\+")));
			var path = others.removeFirst().split(">");
			parts.put(equals < 0 ? word : word.substring(0, equals),
					new Where(path[0], path.length > 1 ? path[0] + "/" + path[1] : path[0], List.copyOf(others)));
		}
	}
}
