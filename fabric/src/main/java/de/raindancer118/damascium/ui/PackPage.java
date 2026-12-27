package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.WholeFile;
import de.raindancer118.damascium.shaders.Menu;
import de.raindancer118.damascium.shaders.Options;
import de.raindancer118.damascium.shaders.Profiles;
import de.raindancer118.damascium.shaders.ShaderPack;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The settings a shader pack brings along, as pages like all others. The pack decides what stands where and what it is called. */
final class PackPage {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** More choices than this do not fit next to each other. */
	private static final int MAX_CHOICES = 3;
	/** Of all choices together, for the same reason. */
	private static final int MAX_LETTERS = 28;

	private static final Menu.Screen NO_SCREEN = new Menu.Screen(1, List.of());

	private final ShaderPacks packs;
	private final String pack;
	private final String language;
	/** Our own texts by their key. */
	private final UnaryOperator<String> words;

	private Menu menu;
	private Options options;
	private Profiles profiles;
	/** Those of the pack by their key, in English if it does not speak the language of the game. */
	private Map<String, String> texts;
	/** What the player had put together himself before he chose a profile, so that he can go back. */
	private Map<String, String> ownMix = Map.of();
	/** Whether options were changed since the pack was read. What stands on its screens may depend on them. */
	private boolean isOutdated;

	/** @param words our own texts by their key */
	PackPage(ShaderPacks packs, String pack, String language, UnaryOperator<String> words) throws IOException {
		this.packs = packs;
		this.pack = pack;
		this.language = language;
		this.words = words;
		read();
	}

	private void read() throws IOException {
		try (var opened = packs.open(pack)) {
			menu = opened.menu();
			options = opened.options();
			profiles = opened.profiles();
			texts = new HashMap<>(opened.language("en_us"));
			texts.putAll(opened.language(language));
		}
		isOutdated = false;
		rememberMix();
	}

	private void rememberMix() {
		if (!profiles.all().isEmpty() && profiles.current(options) == null) {
			ownMix = valuesInProfiles();
		}
	}

	/** @return the current value of every option that a profile changes */
	private Map<String, String> valuesInProfiles() {
		var values = new HashMap<String, String>();
		for (var profile : profiles.all()) {
			for (var key : profile.values().keySet()) {
				if (options.get(key) != null) {
					values.put(key, options.value(key));
				}
			}
		}
		return values;
	}

	/**
	 * One screen of the pack as a page.
	 *
	 * @param screen its name, which is empty for the first one
	 * @param enter shows another screen of the pack
	 */
	Pages page(String screen, Consumer<String> enter) {
		if (isOutdated) {
			try {
				read();
			} catch (IOException failure) {
				LOG.warn("Cannot read the settings of {} again", pack, failure);
			}
		}
		var groups = new ArrayList<List<Option<?>>>();
		var group = new ArrayList<Option<?>>();
		for (var entry : menu.screens.getOrDefault(screen, NO_SCREEN).entries()) {
			switch (entry.kind()) {
				case EMPTY -> {
					groups.add(group);
					group = new ArrayList<>();
				}
				case PROFILE -> group.add(profile());
				case SCREEN -> group.add(link(entry.name(), enter));
				case OPTION -> group.add(option(entry.name()));
			}
		}
		groups.add(group);
		if (screen.isEmpty() && !options.all().isEmpty()) {
			groups.add(actions());
		}
		groups.removeIf(List::isEmpty);
		packs.watch(numbersOn(screen));
		return new Pages(screen.isEmpty() ? PackFolder.label(pack) : textOf("screen." + screen, screen),
				options.all().isEmpty() ? words.apply("note.nothingToSet") : "", Icon.SHADERS, List.copyOf(groups));
	}

	/** @return the options of a screen that are no switches */
	private Set<String> numbersOn(String screen) {
		return menu.screens.getOrDefault(screen, NO_SCREEN).entries().stream().filter(entry -> entry.kind() == Menu.Kind.OPTION)
				.map(Menu.Entry::name).filter(name -> !options.get(name).toggle()).collect(Collectors.toSet());
	}

	/** What can be done with all options of the pack at once. */
	private List<Option<?>> actions() {
		return List.of(
				new Option.Action(words.apply("option.resetPack"), About.NOTHING, words.apply("value.reset"),
						() -> change(defaultsOfChanged())),
				new Option.Action(words.apply("option.savePack"), About.textOnly(words.apply("info.savePack")), words.apply("value.save"),
						() -> PackFolder.chooseFile(true, PackFolder.label(pack) + ".txt", this::save)),
				new Option.Action(words.apply("option.loadPack"), About.textOnly(words.apply("info.loadPack")), words.apply("value.load"),
						() -> PackFolder.chooseFile(false, "", this::load)));
	}

	private Option<?> link(String screen, Consumer<String> enter) {
		return new Option.Action(textOf("screen." + screen, screen), About.textOnly(textOf("screen." + screen + ".comment", "")),
				words.apply("value.open"), () -> enter.accept(screen));
	}

	/** All profiles of the pack, and the player's own mix if none of them is set. */
	private Option<?> profile() {
		return pickOrRange(textOf("profile", words.apply("option.preset")), About.textOnly(textOf("profile.comment", "")), profiles.all(),
				profile -> profile == null ? words.apply("preset.own") : textOf("profile." + profile.name(), profile.name()),
				() -> profiles.current(options), profile -> change(profile == null ? ownMix : profile.values()), true, !ownMix.isEmpty());
	}

	private Option<?> option(String key) {
		var option = options.get(key);
		var name = textOf("option." + key, key);
		var about = About.textOnly(textOf("option." + key + ".comment", option.comment()));
		if (option.toggle()) {
			return new Option.Toggle(name, about, () -> options.value(key).equals("true"), on -> change(Map.of(key, on.toString())));
		}
		var values = new LinkedHashSet<>(option.values());
		// A profile may use a value that is missing in the list of the author, and so may the player's file
		profiles.all().stream().map(profile -> profile.values().get(key)).filter(Objects::nonNull).forEach(values::add);
		values.add(options.value(key));
		return pickOrRange(name, about, List.copyOf(values),
				value -> (textOf("prefix." + key, "") + textOf("value." + key + "." + value, value) + textOf("suffix." + key, "")).strip(),
				() -> options.value(key), value -> change(Map.of(key, value)), !menu.sliders.contains(key), false);
	}

	/**
	 * Next to each other if they fit there, otherwise on a slider.
	 *
	 * @param get may return null if none of them is set
	 * @param sideBySide false if the author of the pack wants a slider
	 * @param offersNone whether the slider begins with none of them
	 */
	private static <T> Option<?> pickOrRange(String name, About about, List<T> choices, Function<T, String> label, Supplier<T> get,
			Consumer<T> set, boolean sideBySide, boolean offersNone) {
		if (sideBySide && choices.size() <= MAX_CHOICES && choices.stream().map(label).mapToInt(String::length).sum() <= MAX_LETTERS) {
			return new Option.Pick<>(name, about, choices, label, get, set);
		}
		// Before the first one means none of them
		Function<Integer, T> at = index -> index < 0 ? null : choices.get(index);
		return new Option.Range(name, about, offersNone ? -1 : 0, choices.size() - 1, 1, true, index -> label.apply(at.apply(index)),
				() -> Option.indexOf(choices, get.get()), index -> set.accept(at.apply(index)));
	}

	private void change(Map<String, String> values) {
		try {
			packs.change(pack, values);
			// Reading everything again takes too long for each step of a slider
			options.change(values);
			isOutdated = true;
			rememberMix();
		} catch (IOException failure) {
			LOG.warn("Cannot change the options of {}", pack, failure);
		}
	}

	/** @return what the pack itself would choose, for each option that has another value */
	private Map<String, String> defaultsOfChanged() {
		var defaults = new HashMap<String, String>();
		options.changed().keySet().forEach(key -> defaults.put(key, options.get(key).standard()));
		return defaults;
	}

	/** Writes the changed options the way Iris and OptiFine can read them as well. */
	void save(Path file) {
		var lines = new TreeMap<>(options.changed()).entrySet().stream().map(option -> option.getKey() + "=" + option.getValue()).toList();
		try {
			WholeFile.write(file, String.join("\n", lines));
		} catch (IOException failure) {
			LOG.warn("Cannot write {}", file, failure);
		}
	}

	/** Afterwards the pack is set like whoever saved the file had it, whatever was changed here. */
	void load(Path file) {
		var values = defaultsOfChanged();
		try {
			ShaderPack.settings(file).forEach((key, value) -> {
				if (options.get(key) != null) {
					values.put(key, value);
				}
			});
		} catch (IOException | RuntimeException broken) {
			LOG.warn("Cannot read {}", file, broken);
			return;
		}
		change(values);
	}

	private String textOf(String key, String otherwise) {
		// Packs colour their texts the way chat does
		return texts.getOrDefault(key, otherwise).replaceAll("§.", "");
	}
}
