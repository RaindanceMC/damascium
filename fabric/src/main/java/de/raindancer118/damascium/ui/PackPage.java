package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.shaders.Menu;
import de.raindancer118.damascium.shaders.Options;
import de.raindancer118.damascium.shaders.Profiles;
import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.slf4j.LoggerFactory;

/** The settings a shader pack brings along, as pages like all others. The pack decides what stands where and what it is called. */
final class PackPage {
	/** More choices than this do not fit next to each other. */
	private static final int MOST_CHOICES = 3;
	private static final int MOST_LETTERS = 28;

	private final ShaderPacks packs;
	final String pack;
	private final String language;
	private final UnaryOperator<String> words;
	private Menu menu;
	private Options options;
	private Profiles profiles;
	private Map<String, String> texts;
	/** What the player had put together himself before he chose a profile, so that he can go back. */
	private Map<String, String> ownMix = Map.of();

	/** @param words our own texts by their key */
	PackPage(ShaderPacks packs, String pack, String language, UnaryOperator<String> words) throws IOException {
		this.packs = packs;
		this.pack = pack;
		this.language = language;
		this.words = words;
		read();
	}

	/** Looks at the pack again, its files may have changed. */
	void read() throws IOException {
		try (var opened = packs.open(pack)) {
			menu = opened.menu();
			options = opened.options();
			profiles = opened.profiles();
			texts = new HashMap<>(opened.language("en_us"));
			texts.putAll(opened.language(language));
		}
		if (!profiles.all().isEmpty() && profiles.current(options) == null) {
			ownMix = new HashMap<>();
			for (var profile : profiles.all()) {
				for (var key : profile.values().keySet()) {
					if (options.get(key) != null) {
						ownMix.put(key, options.value(key));
					}
				}
			}
		}
	}

	/**
	 * @param screen of the pack, the first one has an empty name
	 * @param enter shows another screen of the pack
	 */
	Pages page(String screen, Consumer<String> enter) {
		var groups = new ArrayList<List<Option<?>>>();
		var group = new ArrayList<Option<?>>();
		for (var entry : menu.screens.getOrDefault(screen, new Menu.Screen(1, List.of())).entries()) {
			switch (entry.kind()) {
				case EMPTY -> {
					groups.add(group);
					group = new ArrayList<>();
				}
				case PROFILE -> group.add(profile());
				case SCREEN -> group.add(new Option.Action(text("screen." + entry.name(), entry.name()),
						About.only(text("screen." + entry.name() + ".comment", "")), words.apply("value.open"),
						() -> enter.accept(entry.name())));
				case OPTION -> group.add(option(entry.name()));
			}
		}
		groups.add(group);
		if (screen.isEmpty() && !options.all().isEmpty()) {
			groups.add(List.of(
					new Option.Action(words.apply("option.resetPack"), About.NOTHING, words.apply("value.reset"), this::reset),
					new Option.Action(words.apply("option.savePack"), About.only(words.apply("info.savePack")), words.apply("value.save"),
							() -> PackFolder.choose(true, PackFolder.label(pack) + ".txt", this::save)),
					new Option.Action(words.apply("option.loadPack"), About.only(words.apply("info.loadPack")), words.apply("value.load"),
							() -> PackFolder.choose(false, "", this::load))));
		}
		groups.removeIf(List::isEmpty);
		return new Pages(screen.isEmpty() ? PackFolder.label(pack) : text("screen." + screen, screen),
				options.all().isEmpty() ? words.apply("note.nothingToSet") : "", Icon.SHADERS, List.copyOf(groups));
	}

	private Option<?> profile() {
		return pick(text("profile", words.apply("option.preset")), About.only(text("profile.comment", "")), profiles.all(),
				profile -> profile == null ? words.apply("preset.own") : text("profile." + profile.name(), profile.name()),
				() -> profiles.current(options), profile -> change(profile == null ? ownMix : profile.values()), true);
	}

	private Option<?> option(String key) {
		var option = options.get(key);
		var name = text("option." + key, key);
		var about = About.only(text("option." + key + ".comment", option.comment()));
		if (option.toggle()) {
			return new Option.Toggle(name, about, () -> options.value(key).equals("true"), on -> change(Map.of(key, on.toString())));
		}
		var values = new LinkedHashSet<>(option.values());
		// A profile may use a value that is missing in the list of the author, and so may the player's file
		profiles.all().stream().map(profile -> profile.values().get(key)).filter(value -> value != null).forEach(values::add);
		values.add(options.value(key));
		return pick(name, about, List.copyOf(values),
				value -> (text("prefix." + key, "") + text("value." + key + "." + value, value) + text("suffix." + key, "")).strip(),
				() -> options.value(key), value -> change(Map.of(key, value)), !menu.sliders.contains(key));
	}

	/** Next to each other if they fit there, otherwise on a slider. */
	private static <T> Option<?> pick(String name, About about, List<T> choices, Function<T, String> label, Supplier<T> get,
			Consumer<T> set, boolean sideBySide) {
		if (sideBySide && choices.size() <= MOST_CHOICES && choices.stream().map(label).mapToInt(String::length).sum() <= MOST_LETTERS) {
			return new Option.Pick<>(name, about, choices, label, get, set);
		}
		// Before the first one means none of them
		Function<Integer, T> at = index -> index < 0 ? null : choices.get(index);
		return new Option.Range(name, about, 0, choices.size() - 1, 1, true, index -> label.apply(at.apply(index)),
				() -> choices.indexOf(get.get()), index -> set.accept(at.apply(index)));
	}

	private void change(Map<String, String> values) {
		try {
			packs.change(pack, values);
			read();
		} catch (IOException failure) {
			LoggerFactory.getLogger("Damascium").warn("Cannot change the options of {}", pack, failure);
		}
	}

	private Map<String, String> standard() {
		var standard = new HashMap<String, String>();
		options.changed().keySet().forEach(key -> standard.put(key, options.get(key).standard()));
		return standard;
	}

	private void reset() {
		change(standard());
	}

	/** Writes what Iris and OptiFine can read as well. */
	void save(Path file) {
		var lines = new TreeMap<>(options.changed()).entrySet().stream().map(option -> option.getKey() + "=" + option.getValue()).toList();
		try {
			Files.write(file, lines);
		} catch (IOException failure) {
			LoggerFactory.getLogger("Damascium").warn("Cannot write {}", file, failure);
		}
	}

	/** Afterwards the pack is set like whoever saved the file had it, whatever was changed here. */
	void load(Path file) {
		var values = standard();
		try {
			ShaderPack.settings(file).forEach((key, value) -> {
				if (options.get(key) != null) {
					values.put(key, value);
				}
			});
		} catch (IOException | RuntimeException broken) {
			LoggerFactory.getLogger("Damascium").warn("Cannot read {}", file, broken);
			return;
		}
		change(values);
	}

	private String text(String key, String otherwise) {
		// Packs colour their texts the way chat does
		return texts.getOrDefault(key, otherwise).replaceAll("§.", "");
	}
}
