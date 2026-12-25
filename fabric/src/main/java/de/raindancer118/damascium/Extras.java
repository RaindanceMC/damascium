package de.raindancer118.damascium;

import de.raindancer118.damascium.effects.Living;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Everything that does not look like Minecraft, to be turned off and on again at once. Options that are about speed are none of it. Read
 * before the game has started, so nothing of Minecraft may be named here.
 */
public final class Extras {
	/** The settings that belong to it, with the values that leave the picture as Minecraft draws it. */
	static final Map<String, Object> PLAIN = new TreeMap<>();

	static {
		for (var name : List.of("skinDepth", "bendingCapes", "smoothLids", "chatSlide", "lookedAt", "gearState", "effectTimes", "pickedUp",
				"tooltipPictures")) {
			PLAIN.put(name, false);
		}
		for (var name : List.of("christmasChests", "nightEyes", "cameraLean", "softLanding", "idleBreath", "lowHealth", "chatTimes",
				"crosshair")) {
			PLAIN.put(name, 0);
		}
		for (var name : Living.names()) {
			PLAIN.put(name, Living.NONE.value(name));
		}
	}

	private Extras() {}

	public static boolean isAnyOn(Settings settings) {
		return PLAIN.entrySet().stream().anyMatch(extra -> !settings.value(extra.getKey()).equals(extra.getValue()));
	}

	/** Turns everything off and remembers the mix. What was remembered already and is still off stays in it. */
	public static void turnOff(Settings settings) {
		var mix = mix(settings);
		PLAIN.forEach((name, plain) -> {
			var value = settings.value(name);
			if (!value.equals(plain)) {
				mix.put(name, value.toString());
				settings.put(name, plain.toString());
			}
		});
		var text = new StringBuilder();
		mix.forEach((name, value) -> text.append(text.isEmpty() ? "" : ",").append(name).append('=').append(value));
		settings.extrasMix = text.toString();
	}

	/** Brings the mix back. What was turned on in the meantime stays. Without a mix it is what a new installation has. */
	public static void bringBack(Settings settings) {
		var mix = mix(settings);
		if (mix.isEmpty()) {
			Living.SOME.apply(settings);
			return;
		}
		mix.forEach((name, value) -> {
			if (settings.value(name).equals(PLAIN.get(name))) {
				settings.put(name, value);
			}
		});
		settings.extrasMix = "";
		settings.keepWithinReason();
	}

	/** Whether the mixins of the living world are needed, now or as soon as somebody brings it back. */
	public static boolean needEffects(Settings settings) {
		var mix = mix(settings);
		return Living.isAnyOn(settings) || Living.names().stream().anyMatch(mix::containsKey);
	}

	/** @return the values by their names, without anything that is none of ours */
	private static Map<String, String> mix(Settings settings) {
		var mix = new TreeMap<String, String>();
		for (var part : settings.extrasMix.split(",")) {
			var pair = part.split("=", 2);
			if (pair.length == 2 && PLAIN.containsKey(pair[0])) {
				mix.put(pair[0], pair[1]);
			}
		}
		return mix;
	}
}
