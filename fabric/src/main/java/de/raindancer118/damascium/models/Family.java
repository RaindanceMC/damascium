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
	/** For each variant, what gives way and what comes instead, by the place in Minecraft's model */
	final List<Set<String>> replaced;
	final List<Map<String, List<Shape.Piece>>> content;
	/** For each variant, null for the usual one */
	final List<ResourceLocation> textures = new ArrayList<>();
	final boolean changesAround;
	private final ModelNames.Model model;
	private final String folder;
	/** By the number in the name of the file */
	private final Map<Integer, Integer> numbers;
	/** null if there is only one model and nothing asks which rule counts */
	private final Rules rules;
	private final Set<String> named = new HashSet<>();
	private final Map<String, String> others = new HashMap<>();
	private double[] nobody;

	Family(List<Variant> variants, Map<Integer, Integer> numbers, ModelNames.Model model, Rules rules, String folder) {
		this.variants = variants;
		this.numbers = numbers;
		this.model = model;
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

	/** @return the part with a name in packs that this one belongs to */
	String owner(String path) {
		var at = path;
		while (!others.containsKey(at) && !named.contains(at)) {
			at = at.substring(0, Math.max(0, at.lastIndexOf('/')));
		}
		return others.getOrDefault(at, at);
	}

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

	/** Blocks remember nothing. */
	double[] nobody() {
		if (nobody == null || nobody.length < Shapes.firstMemory().length) {
			nobody = new double[Shapes.firstMemory().length];
		}
		System.arraycopy(Shapes.firstMemory(), 0, nobody, 0, nobody.length);
		return nobody;
	}

	ResourceLocation texture(String name) {
		var file = Shapes.file(name, folder);
		return ResourceLocation.parse(file.endsWith(".png") ? file : file + ".png");
	}
}
