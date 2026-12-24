package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.mixin.ui.OptionInstanceAccessor;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.resources.language.I18n;

/** One row of the settings, whether the value belongs to Minecraft or to Damascium. */
sealed interface Option<T> {
	String name();

	About about();

	T value();

	void change(T value);

	/** @param state something to know about it besides its value, may be empty */
	record Toggle(String name, About about, Supplier<String> state, Supplier<Boolean> get, Consumer<Boolean> set)
			implements Option<Boolean> {
		Toggle(String name, About about, Supplier<Boolean> get, Consumer<Boolean> set) {
			this(name, about, () -> "", get, set);
		}

		@Override
		public Boolean value() {
			return get.get();
		}

		@Override
		public void change(Boolean value) {
			set.accept(value);
		}
	}

	/** @param late true if changing it is so much work that it waits until the slider is let go */
	record Range(String name, About about, int least, int most, int step, boolean late, Function<Integer, String> label,
			Supplier<Integer> get, Consumer<Integer> set)
			implements Option<Integer> {
		@Override
		public Integer value() {
			return get.get();
		}

		@Override
		public void change(Integer value) {
			set.accept(value);
		}
	}

	record Pick<T>(String name, About about, List<T> choices, Function<T, String> label, Supplier<T> get, Consumer<T> set)
			implements Option<T> {
		@Override
		public T value() {
			return get.get();
		}

		@Override
		public void change(T value) {
			set.accept(value);
		}
	}

	/** One of several rows of which exactly one is chosen. */
	record Entry(String name, About about, Supplier<String> state, String id, Supplier<String> get, Consumer<String> set)
			implements Option<String> {
		@Override
		public String value() {
			return get.get();
		}

		@Override
		public void change(String value) {
			set.accept(value);
		}
	}

	/** Has no value, only something to do. */
	record Action(String name, About about, String label, Runnable action) implements Option<Boolean> {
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
		return Words.calm(option.toString(), Words.language());
	}

	static Toggle toggle(String key, OptionInstance<Boolean> option) {
		return new Toggle(name(option), About.of(key), option::get, option::set);
	}

	static Range range(String key, OptionInstance<Integer> option, int least, int most, int step, boolean late,
			Function<Integer, String> label) {
		return new Range(name(option), About.of(key), least, most, step, late, label, option::get, option::set);
	}

	@SafeVarargs
	static <T> Pick<T> pick(String key, OptionInstance<T> option, Consumer<T> afterwards, T... choices) {
		return new Pick<>(name(option), About.of(key), List.of(choices), value -> plain(option, value), option::get, value -> {
			option.set(value);
			afterwards.accept(value);
		});
	}

	/** Some labels repeat the name of the option, which already stands in front of them. */
	@SuppressWarnings("unchecked")
	private static <T> String plain(OptionInstance<T> option, T value) {
		var text = ((OptionInstanceAccessor<T>) (Object) option).damascium$label().apply(value).getString();
		if (text.equals(I18n.get("options.off"))) {
			return Words.of("value.off");
		}
		var prefix = option.toString() + ": ";
		// Minecraft is very excited about its fabulous graphics
		return Words.calm((text.startsWith(prefix) ? text.substring(prefix.length()) : text).replaceFirst("!$", ""), Words.language());
	}
}
