package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.mixin.ui.OptionInstanceAccessor;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.resources.language.I18n;

/** One row of the settings, whether the value belongs to Minecraft, to Damascium or to a shader pack. */
sealed interface Option<T> {
	String name();

	About about();

	T value();

	void change(T value);

	/** @return -1 for null, which means none of them. A list from {@link List#of} throws an exception if it is asked for that. */
	static <T> int indexOf(List<T> choices, T value) {
		return value == null ? -1 : choices.indexOf(value);
	}

	/** An option with a value of its own, which is kept somewhere else. */
	sealed interface Stored<T> extends Option<T> {
		Supplier<T> get();

		Consumer<T> set();

		@Override
		default T value() {
			return get().get();
		}

		@Override
		default void change(T value) {
			set().accept(value);
		}
	}

	/**
	 * On or off.
	 *
	 * @param state something to know about it besides its value, may be empty
	 */
	record Toggle(String name, About about, Supplier<String> state, Supplier<Boolean> get, Consumer<Boolean> set)
			implements Stored<Boolean> {
		Toggle(String name, About about, Supplier<Boolean> get, Consumer<Boolean> set) {
			this(name, about, () -> "", get, set);
		}
	}

	/**
	 * A whole number between two bounds.
	 *
	 * @param state something to know about it besides its value, may be empty
	 * @param appliesOnRelease true if changing it is so much work that it waits until the slider is let go
	 */
	record Range(String name, About about, Supplier<String> state, int min, int max, int step, boolean appliesOnRelease,
			Function<Integer, String> label, Supplier<Integer> get, Consumer<Integer> set)
			implements Stored<Integer> {
		Range(String name, About about, int min, int max, int step, boolean appliesOnRelease, Function<Integer, String> label,
				Supplier<Integer> get, Consumer<Integer> set) {
			this(name, about, () -> "", min, max, step, appliesOnRelease, label, get, set);
		}
	}

	/** One of a few values, all of which are visible at once. */
	record Pick<T>(String name, About about, List<T> choices, Function<T, String> label, Supplier<T> get, Consumer<T> set)
			implements Stored<T> {
		Pick<T> named(String name) {
			return new Pick<>(name, about, choices, label, get, set);
		}
	}

	/**
	 * One of several rows of which exactly one is chosen.
	 *
	 * @param state something to know about it, may be empty
	 * @param id the value that stands for this row
	 */
	record Entry(String name, About about, Supplier<String> state, String id, Supplier<String> get, Consumer<String> set)
			implements Stored<String> {}

	/**
	 * Has no value, only something to do.
	 *
	 * @param state how far it has got, may be empty
	 */
	record Action(String name, About about, Supplier<String> state, Supplier<String> label, Runnable action) implements Option<Boolean> {
		Action(String name, About about, String label, Runnable action) {
			this(name, about, () -> "", () -> label, action);
		}

		@Override
		public Boolean value() {
			return false;
		}

		@Override
		public void change(Boolean value) {
			action.run();
		}
	}

	static String name(OptionInstance<?> option) {
		return Words.sentenceCase(option.toString(), Words.language());
	}

	static Toggle toggle(String key, OptionInstance<Boolean> option) {
		return new Toggle(name(option), About.of(key), option::get, option::set);
	}

	static Range range(String key, OptionInstance<Integer> option, int min, int max, int step, boolean appliesOnRelease,
			Function<Integer, String> label) {
		return new Range(name(option), About.of(key), min, max, step, appliesOnRelease, label, option::get, option::set);
	}

	/** @param afterwards runs once the option has its new value */
	static Range range(String key, OptionInstance<Integer> option, int min, int max, int step, boolean appliesOnRelease,
			Function<Integer, String> label, Consumer<Integer> afterwards) {
		return new Range(name(option), About.of(key), min, max, step, appliesOnRelease, label, option::get, value -> {
			option.set(value);
			afterwards.accept(value);
		});
	}

	/** @param afterwards runs once the option has its new value */
	@SafeVarargs
	static <T> Pick<T> pick(String key, OptionInstance<T> option, Consumer<T> afterwards, T... choices) {
		return new Pick<>(name(option), About.of(key), List.of(choices), value -> label(option, value), option::get, value -> {
			option.set(value);
			afterwards.accept(value);
		});
	}

	/** Some labels repeat the name of the option, which already stands in front of them. */
	@SuppressWarnings("unchecked")
	private static <T> String label(OptionInstance<T> option, T value) {
		var text = ((OptionInstanceAccessor<T>) (Object) option).damascium$label().apply(value).getString();
		if (text.equals(I18n.get("options.off"))) {
			return Words.of("value.off");
		}
		var prefix = option.toString() + ": ";
		var withoutName = text.startsWith(prefix) ? text.substring(prefix.length()) : text;
		// Minecraft is very excited about its fabulous graphics
		return Words.sentenceCase(withoutName.replaceFirst("!$", ""), Words.language());
	}
}
