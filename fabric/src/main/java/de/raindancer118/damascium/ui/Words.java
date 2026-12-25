package de.raindancer118.damascium.ui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/**
 * Our own texts. Minecraft only reads language files of mods if Fabric API is there, this works without. Also puts the texts of Minecraft
 * and of servers into a form that fits to ours.
 */
final class Words {
	private static final String ENGLISH = "en_us";
	/** The texts by their key, for each language that was asked for. */
	private static final Map<String, Map<String, String>> LANGUAGES = new HashMap<>();
	/** The first letter of any word but the first. VSync and FPS stay as they are. */
	private static final Pattern CAPITAL = Pattern.compile("(?<= )[A-Z](?=[a-z])");
	/** play.example.net or 192.0.2.7, while 1.21.1 is only a version. */
	private static final Pattern ADDRESS = Pattern
			.compile("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}\\b|\\b\\d{1,3}(\\.\\d{1,3}){3}\\b|\\[?[0-9a-f]*:[0-9a-f:]+:[0-9a-f]*");

	private Words() {}

	/** Of the game, like de_de. */
	static String language() {
		var manager = Minecraft.getInstance().getLanguageManager();
		return manager == null ? ENGLISH : manager.getSelected();
	}

	/**
	 * @param values for the places in the text that wait for one
	 * @return in the language of the game, in English if there is no translation, or the key if there is no such text
	 */
	static String of(String key, Object... values) {
		var language = language();
		// Austrians and Swiss read German as well
		var text = textsOf(language.startsWith("de_") ? "de_de" : language).get(key);
		if (text == null) {
			text = textsOf(ENGLISH).getOrDefault(key, key);
		}
		return values.length == 0 ? text : String.format(text, values);
	}

	/** @return what there is to know about an option that its name does not say, mostly nothing */
	static String about(String option) {
		var text = of("info." + option);
		return text.startsWith("info.") ? "" : text;
	}

	/** In English, Minecraft Writes Its Options Like This, next to ours that looks loud. */
	static String sentenceCase(String name, String language) {
		return language.startsWith("en") ? CAPITAL.matcher(name).replaceAll(letter -> letter.group().toLowerCase(Locale.ROOT)) : name;
	}

	/** Minecraft marks buttons that open another screen with dots. */
	static String withoutDots(String text) {
		return text.replaceFirst("\\s*(\\.\\.\\.|…)$", "");
	}

	/** Who streams does not want everybody to know where to find the server. Some name it after its address. */
	static boolean containsAddress(String name, String address) {
		var host = address.replaceFirst(":\\d+$", "").strip().toLowerCase(Locale.ROOT);
		return !host.isEmpty() && name.toLowerCase(Locale.ROOT).contains(host) || ADDRESS.matcher(name).find();
	}

	/** @return the number with two digits behind the point, or the comma */
	static String hundredths(double value) {
		return String.format(Locale.forLanguageTag(language().replace('_', '-')), "%.2f", value);
	}

	private static Map<String, String> textsOf(String language) {
		return LANGUAGES.computeIfAbsent(language, Words::read);
	}

	/** @return nothing for a language that we do not speak */
	private static Map<String, String> read(String language) {
		try (var stream = Words.class.getResourceAsStream("/assets/damascium/lang/" + language + ".json")) {
			if (stream == null) {
				return Map.of();
			}
			var type = new TypeToken<Map<String, String>>() {}.getType();
			return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), type);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
