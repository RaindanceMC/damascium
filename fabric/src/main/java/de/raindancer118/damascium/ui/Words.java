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

/** Our own texts. Minecraft only reads language files of mods if Fabric API is there, this works without. */
final class Words {
	private static final Map<String, Map<String, String>> LANGUAGES = new HashMap<>();
	/** VSync and FPS stay as they are. */
	private static final Pattern CAPITAL = Pattern.compile("(?<= )[A-Z](?=[a-z])");
	/** play.example.net or 192.0.2.7, while 1.21.1 is only a version. */
	private static final Pattern ADDRESS = Pattern
			.compile("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}\\b|\\b\\d{1,3}(\\.\\d{1,3}){3}\\b|\\[?[0-9a-f]*:[0-9a-f:]+:[0-9a-f]*");

	private Words() {}

	/** Of the game, like de_de. */
	static String language() {
		var manager = Minecraft.getInstance().getLanguageManager();
		return manager == null ? "en_us" : manager.getSelected();
	}

	static String of(String key, Object... values) {
		var language = language();
		// Austrians and Swiss read German as well
		var text = language(language.startsWith("de_") ? "de_de" : language).get(key);
		if (text == null) {
			text = language("en_us").getOrDefault(key, key);
		}
		return values.length == 0 ? text : String.format(text, values);
	}

	/** @return what there is to know about an option that its name does not say, mostly nothing */
	static String about(String option) {
		var text = of("info." + option);
		return text.startsWith("info.") ? "" : text;
	}

	/** In English, Minecraft Writes Its Options Like This, next to ours that looks loud. */
	static String calm(String name, String language) {
		return language.startsWith("en") ? CAPITAL.matcher(name).replaceAll(letter -> letter.group().toLowerCase(Locale.ROOT)) : name;
	}

	/** Minecraft marks buttons that open another screen with dots. */
	static String label(String text) {
		return text.replaceFirst("\\s*(\\.\\.\\.|…)$", "");
	}

	/** Who streams does not want everybody to know where to find the server. Some name it after its address. */
	static boolean tellsAddress(String name, String address) {
		var host = address.replaceFirst(":\\d+$", "").strip().toLowerCase(Locale.ROOT);
		return !host.isEmpty() && name.toLowerCase(Locale.ROOT).contains(host) || ADDRESS.matcher(name).find();
	}

	private static Map<String, String> language(String code) {
		return LANGUAGES.computeIfAbsent(code, missing -> {
			try (var stream = Words.class.getResourceAsStream("/assets/damascium/lang/" + code + ".json")) {
				return stream == null ? Map.of()
						: new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8),
								new TypeToken<Map<String, String>>() {}.getType());
			} catch (IOException failure) {
				throw new IllegalStateException(failure);
			}
		});
	}
}
