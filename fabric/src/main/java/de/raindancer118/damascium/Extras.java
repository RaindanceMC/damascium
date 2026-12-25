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
				"tooltipPictures", "bushyLeaves", "fullPetals", "fluffyWool", "redstoneSigns")) {
			PLAIN.put(name, false);
		}
		for (var name : List.of("christmasChests", "nightEyes", "cameraLean", "softLanding", "idleBreath", "lowHealth", "chatTimes",
				"crosshair", "cropShape")) {
			PLAIN.put(name, 0);
		}
		PLAIN.put("flamesInView", 100);
		for (var name : Atmosphere.names()) {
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
		settings.extrasMix = Mix.write(mix);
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
		var own = Mix.read(settings.ownMix);
		return Living.isAnyOn(settings) || Living.names().stream().anyMatch(name -> mix.containsKey(name)
				|| own.containsKey(name) && !own.get(name).equals(Living.NONE.value(name).toString()));
	}

	/** @return the values by their names, without anything that is none of ours */
	private static Map<String, String> mix(Settings settings) {
		var mix = Mix.read(settings.extrasMix);
		mix.keySet().retainAll(PLAIN.keySet());
		return mix;
	}
}
