package de.raindancer118.damascium.models;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** All looks a pack gives one of Minecraft's models, and which entity gets which. */
final class Family {
	final List<Variant> variants;
	/** For each variant, the parts of Minecraft's model that give way. */
	final List<Set<String>> replaced;
	/** For each variant, the pieces that come instead, by the part they go into. */
	final List<Map<String, List<Shape.Piece>>> content;
	/** For each variant, null for the usual one. */
	final List<ResourceLocation> textures = new ArrayList<>();
	final boolean changesAround;
	private final String folder;
	/** Where in {@link #variants} each one is, by the number in the name of its file. */
	private final Map<Integer, Integer> numbers;
	/** null if there is only one model and nothing asks which rule counts. */
	private final Rules rules;
	/** The parts of Minecraft's model that have a name in packs. */
	private final Set<String> named = new HashSet<>();
	/** Parts that have none, but belong to one of those and are not below it. */
	private final Map<String, String> others = new HashMap<>();
	private double[] blankMemory;

	Family(List<Variant> variants, Map<Integer, Integer> numbers, ModelNames.Model model, Rules rules, String folder) {
		this.variants = variants;
		this.numbers = numbers;
		this.rules = rules;
		this.folder = folder;
		replaced = variants.stream().map(Variant::replaced).toList();
		content = variants.stream().map(Variant::content).toList();
		changesAround = variants.stream().anyMatch(variant -> variant.changesAround() || variant.shape.shadow() >= 0);
		for (var variant : variants) {
			textures.add(variant.shape.texture() == null ? null : texture(variant.shape.texture()));
		}
		named.add("");
		for (var where : model.parts().values()) {
			named.add(where.path());
			where.others().forEach(other -> others.put(other, where.path()));
		}
	}

	/** @return the part with a name in packs that this one belongs to, "" for the whole model */
	String owner(String path) {
		var at = path;
		while (!others.containsKey(at) && !named.contains(at)) {
			at = at.substring(0, Math.max(0, at.lastIndexOf('/')));
		}
		return others.getOrDefault(at, at);
	}

	/** Whether Minecraft may hide the part in favour of one that gave way together with it. */
	boolean isAlwaysThere(String path) {
		return others.containsValue(path) && replaced.stream().anyMatch(all -> all.contains(path));
	}

	/** @return the variant for this entity */
	int choose(Entity entity, Memory memory) {
		if (rules == null) {
			return 0;
		}
		rules.choose(entity, memory);
		return numbers.getOrDefault(memory.model, 0);
	}

	/** @return for blocks, which remember nothing: every time as it is in the beginning */
	double[] blankMemory() {
		var first = PackModels.firstMemory();
		if (blankMemory == null || blankMemory.length < first.length) {
			blankMemory = new double[first.length];
		}
		System.arraycopy(first, 0, blankMemory, 0, blankMemory.length);
		return blankMemory;
	}

	/** @param name in the file of a model */
	ResourceLocation texture(String name) {
		var file = ShapeFiles.path(name, folder);
		return ResourceLocation.parse(file.endsWith(".png") ? file : file + ".png");
	}
}
