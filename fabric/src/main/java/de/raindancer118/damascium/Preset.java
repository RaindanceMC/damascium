package de.raindancer118.damascium;

import java.util.Map;
import java.util.TreeMap;

/**
 * Everything that trades quality of the picture for speed, set at once and named after the computer that it is made for. What the player
 * had before the first of them is kept, so {@link #OWN} brings it back. Read before the game has started, so nothing of Minecraft may be
 * named here.
 */
public enum Preset {
	/** Any mix that is none of the others. */
	OWN(Map.of(), Map.of()),
	/** What a new installation has. The options of Minecraft are as the player had them. */
	MINECRAFT(picture(Atmosphere.NONE).with(Extras.PLAIN), Map.of()),
	/** The performance mode: gives up all that is not needed to play. Mobs, players, item frames, fog and the light of the world stay. */
	POTATO(picture(Atmosphere.NONE).with(Extras.PLAIN).with(Map.ofEntries(
			Map.entry("shaderResolution", 50), Map.entry("shadowDistance", 2), Map.entry("leaves", 1), Map.entry("leafDistance", 0),
			Map.entry("grassDistance", 0), Map.entry("nearbyThings", 50), Map.entry("horizonPlants", 0), Map.entry("rain", false),
			Map.entry("rainSplashes", false), Map.entry("anyParticles", false), Map.entry("animations", false),
			Map.entry("vignette", false), Map.entry("stars", false), Map.entry("enchantingBooks", false))),
			game("FAST", "OFF", "MINIMAL", false, 0, 0.75, 6)),
	TOASTER(picture(Atmosphere.NONE).with(Map.of("shaderResolution", 65, "shadowDistance", 4, "leaves", 1, "leafDistance", 0,
			"nearbyThings", 50, "horizonPlants", 0, "rainReach", 1, "rainSplashes", false)),
			game("FAST", "FAST", "DECREASED", false, 1, 1, 8)),
	INTEGRATED(picture(Atmosphere.NONE).with(Map.of("shaderResolution", 75, "shadowDistance", 8, "leafDistance", 6, "nearbyThings", 75,
			"rainReach", 1)), game("FANCY", "FAST", "ALL", true, 1, 1, 10)),
	/** Better than Minecraft: light, air and wind of our own, and land far beyond the chunks. */
	DEDICATED(picture(Atmosphere.FULL).with(Map.of("horizon", 64)), game("FANCY", "FANCY", "ALL", true, 2, 1, 16));

	/** Beyond the farthest render distance. */
	public static final int EVERYWHERE = 33;

	private final Map<String, Object> ours;
	private final Map<String, String> game;

	/** The options of Minecraft that belong to it, by names of their own. */
	public interface GameOptions {
		/** @return all of them with the values that they have */
		Map<String, String> now();

		void put(String name, String value);
	}

	Preset(Map<String, Object> ours, Map<String, String> game) {
		this.ours = Map.copyOf(ours);
		this.game = game;
	}

	/** The parts of the picture that all of them set, with the values that change nothing. */
	private static Values picture(Atmosphere atmosphere) {
		var values = new Values();
		values.putAll(Map.of("shaderResolution", 100, "shadowDistance", EVERYWHERE, "leaves", 0, "leafDistance", EVERYWHERE,
				"grassDistance", EVERYWHERE, "nearbyThings", 100, "horizon", 0, "horizonPlants", Settings.ALL_PLANTS, "rainReach", 0));
		for (var name : new String[] {"rain", "rainSplashes", "anyParticles", "animations", "vignette", "stars", "enchantingBooks"}) {
			values.put(name, true);
		}
		Atmosphere.names().forEach(name -> values.put(name, atmosphere.value(name)));
		return values;
	}

	private static Map<String, String> game(String graphics, String clouds, String particles, boolean entityShadows, int biomeBlend,
			double entityDistance, int renderDistance) {
		return Map.of("mc.graphics", graphics, "mc.clouds", clouds, "mc.particles", particles, "mc.entityShadows",
				Boolean.toString(entityShadows), "mc.biomeBlend", Integer.toString(biomeBlend), "mc.entityDistance",
				Double.toString(entityDistance), "mc.renderDistance", Integer.toString(renderDistance));
	}

	private static final class Values extends TreeMap<String, Object> {
		Values with(Map<String, Object> others) {
			putAll(others);
			return this;
		}
	}

	/** @return our own settings with the values that they get */
	Map<String, Object> ours() {
		return ours;
	}

	/** @return the options of Minecraft with the values that they get */
	Map<String, String> game() {
		return game;
	}

	public static Preset of(Settings settings, GameOptions options) {
		var now = options.now();
		for (var preset : values()) {
			if (preset != OWN && preset.isSet(settings, now)) {
				return preset;
			}
		}
		return OWN;
	}

	private boolean isSet(Settings settings, Map<String, String> now) {
		return ours.entrySet().stream().allMatch(entry -> settings.value(entry.getKey()).equals(entry.getValue()))
				&& now.entrySet().containsAll(game.entrySet());
	}

	public void apply(Settings settings, GameOptions options) {
		var mix = ownMix(settings, options);
		settings.ownMix = this == OWN ? "" : Mix.write(mix);
		var wanted = new TreeMap<>(mix);
		ours.forEach((name, value) -> wanted.put(name, value.toString()));
		wanted.putAll(game);
		for (var name : MINECRAFT.ours.keySet()) {
			if (wanted.containsKey(name)) {
				settings.put(name, wanted.get(name));
			}
		}
		for (var name : options.now().keySet()) {
			if (wanted.containsKey(name)) {
				options.put(name, wanted.get(name));
			}
		}
		settings.keepWithinReason();
	}

	/** Remembers what was there before the presets. What the one that is set now says nothing about may have been changed since. */
	private static Map<String, String> ownMix(Settings settings, GameOptions options) {
		var current = of(settings, options);
		var now = new TreeMap<>(options.now());
		MINECRAFT.ours.keySet().forEach(name -> now.put(name, settings.value(name).toString()));
		if (current != OWN && !settings.ownMix.isEmpty()) {
			now.keySet().removeAll(current.ours.keySet());
			now.keySet().removeAll(current.game.keySet());
			var mix = Mix.read(settings.ownMix);
			mix.putAll(now);
			return mix;
		}
		return now;
	}
}
