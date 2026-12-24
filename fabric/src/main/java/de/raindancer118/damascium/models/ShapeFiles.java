package de.raindancer118.damascium.models;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Finds and reads the models in the resource packs: a .jem file for each one, with a number behind its name for more looks of the same
 * model, and a .properties file that says who gets which.
 */
final class ShapeFiles {
	/** What is in the first one counts more. */
	private static final List<String> FOLDERS = List.of("optifine/cem/", "emf/cem/");
	private static final String MODEL_END = ".jem";
	/** The first look has no number. */
	private static final Pattern NUMBERED = Pattern.compile("(.*?)([2-9]|[1-9]\\d{1,4})");
	/** How much of what is wrong with a file is worth telling */
	private static final int MOST_COMPLAINTS = 5;

	private final ResourceManager resources;
	private final Consumer<String> complain;

	private ShapeFiles(ResourceManager resources, Consumer<String> complain) {
		this.resources = resources;
		this.complain = complain;
	}

	/** @param complain about files that cannot be read, once for each */
	static Map<ModelNames.Model, Family> read(ResourceManager resources, Executor executor, Consumer<String> complain) {
		var reader = new ShapeFiles(resources, complain);
		var files = reader.list();
		var waiting = new LinkedHashMap<ModelNames.Model, CompletableFuture<Family>>();
		for (var model : new LinkedHashSet<>(ModelNames.all().values())) {
			model.names().stream().filter(files::containsKey).findFirst().ifPresent(
					name -> waiting.put(model, CompletableFuture.supplyAsync(() -> reader.family(name, model, files.get(name)), executor)));
		}
		var families = new LinkedHashMap<ModelNames.Model, Family>();
		waiting.forEach((model, future) -> {
			var family = future.join();
			if (family != null) {
				families.put(model, family);
			}
		});
		return families;
	}

	/** @return the files of each model by their number */
	private Map<String, Map<Integer, ResourceLocation>> list() {
		var files = new HashMap<String, Map<Integer, ResourceLocation>>();
		for (var folder : FOLDERS.reversed()) {
			var here = new HashMap<String, Map<Integer, ResourceLocation>>();
			for (var file : resources.listResources(folder.substring(0, folder.length() - 1),
					path -> path.getNamespace().equals("minecraft") && path.getPath().endsWith(MODEL_END)).keySet()) {
				note(file, folder, here);
			}
			files.putAll(here);
		}
		return files;
	}

	/** A model may be in a folder with its own name, and its variants have a number behind theirs. */
	private static void note(ResourceLocation file, String folder, Map<String, Map<Integer, ResourceLocation>> into) {
		var path = file.getPath().substring(folder.length(), file.getPath().length() - MODEL_END.length());
		int slash = path.lastIndexOf('/');
		var name = path.substring(slash + 1);
		var numbered = NUMBERED.matcher(name);
		boolean hasNumber = numbered.matches();
		var base = hasNumber ? numbered.group(1) : name;
		if (slash < 0 || path.substring(0, slash).equals(base)) {
			into.computeIfAbsent(base, any -> new TreeMap<>()).putIfAbsent(hasNumber ? Integer.parseInt(numbered.group(2)) : 1, file);
		}
	}

	/** @return null if none of it can be used */
	private Family family(String name, ModelNames.Model model, Map<Integer, ResourceLocation> files) {
		var variants = new ArrayList<Variant>();
		var first = files.get(1);
		try {
			variants.add(first == null ? minecrafts(name, model) : variant(name, first, model));
		} catch (RuntimeException | StackOverflowError failure) {
			complain(first, "and Minecraft's model stays: " + reason(failure));
			return null;
		}
		var numbers = new HashMap<Integer, Integer>();
		files.forEach((number, file) -> {
			if (number != 1) {
				try {
					var variant = variant(name + number, file, model);
					numbers.put(number, variants.size());
					variants.add(variant);
				} catch (RuntimeException | StackOverflowError failure) {
					complain(file, "and the first model takes its place: " + reason(failure));
				}
			}
		});
		var any = first == null ? files.values().iterator().next() : first;
		var folder = folder(any);
		return new Family(variants, numbers, model, rules(any.withPath(folder + name + ".properties"), numbers), folder);
	}

	/** Changes nothing, for packs that only have other looks next to Minecraft's. */
	private static Variant minecrafts(String name, ModelNames.Model model) {
		return new Variant(name, new Shape(null, -1, List.of()), model, any -> {});
	}

	private Variant variant(String name, ResourceLocation file, ModelNames.Model model) {
		var folder = folder(file);
		Function<String, String> others = other -> text(ResourceLocation.parse(path(other, folder)));
		var complaints = new LinkedHashSet<String>();
		var variant = new Variant(name, Shape.read(text(file), others), model, complaints::add);
		if (!complaints.isEmpty()) {
			int more = complaints.size() - MOST_COMPLAINTS;
			complain(file, "completely: " + complaints.stream().limit(MOST_COMPLAINTS).collect(Collectors.joining("; "))
					+ (more > 0 ? " and " + more + " more" : ""));
		}
		return variant;
	}

	/**
	 * @param numbers of the models besides the first one
	 * @return null if everybody gets the first model
	 */
	private Rules rules(ResourceLocation file, Map<Integer, Integer> numbers) {
		try {
			var text = text(file);
			if (text != null) {
				return Rules.read(text);
			}
		} catch (RuntimeException failure) {
			complain(file, "and the first model counts: " + reason(failure));
			return null;
		}
		return numbers.isEmpty() ? null
				: Rules.any(IntStream.concat(IntStream.of(1), numbers.keySet().stream().mapToInt(i -> i).sorted()).toArray());
	}

	private void complain(ResourceLocation file, String what) {
		complain.accept("Cannot read " + file + " " + what);
	}

	/** Our own words stand for themselves, everything else needs its type to be understood. */
	private static String reason(Throwable failure) {
		boolean isClear = failure instanceof Broken || failure.getMessage() == null && !(failure instanceof StackOverflowError);
		return isClear ? failure.getMessage() : failure.toString();
	}

	/** @return null if there is no such file */
	private String text(ResourceLocation file) {
		var resource = resources.getResource(file).orElse(null);
		if (resource == null) {
			return null;
		}
		try (var reader = resource.openAsReader()) {
			var text = reader.lines().collect(Collectors.joining("\n"));
			// Some editors put this mark at the beginning
			return text.startsWith("\uFEFF") ? text.substring(1) : text;
		} catch (IOException | UncheckedIOException failure) {
			throw new Broken(failure.toString());
		}
	}

	/** @return with a slash at the end */
	private static String folder(ResourceLocation file) {
		return file.getPath().substring(0, file.getPath().lastIndexOf('/') + 1);
	}

	/**
	 * @param folder of the file that names it, with a slash at the end
	 * @return the place in the pack that a name in a file means
	 */
	static String path(String name, String folder) {
		if (name.startsWith("./")) {
			return folder + name.substring(2);
		}
		if (name.startsWith("~/")) {
			return "optifine/" + name.substring(2);
		}
		return name.contains("/") || name.contains(":") ? name : folder + name;
	}
}
