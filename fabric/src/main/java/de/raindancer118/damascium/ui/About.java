package de.raindancer118.damascium.ui;

import java.util.function.Function;

/**
 * What appears next to a setting below the mouse. {@link Tip} draws it.
 *
 * @param key like in the language files, or empty
 * @param text only what the bars cannot say, mostly empty
 * @param effect of a value, or null if it changes neither the picture nor the load
 */
record About(String key, String text, Function<Object, Effect> effect) {
	static final About NOTHING = new About("", "", value -> null);

	/** For our own settings, whose text is in the language files and whose load was measured. */
	static About of(String key) {
		return new About(key, Words.about(key), value -> Effect.of(key, value));
	}

	/** The author of a shader pack may have said something, but nobody knows what it costs. */
	static About textOnly(String text) {
		return new About("", text, value -> null);
	}
}
