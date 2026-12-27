package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Atmosphere;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.effects.Living;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.server.level.ParticleStatus;

/**
 * How good the picture gets with a value and how much work it is, as a number of bars. The load is measured, docs/LOAD.md has the times and
 * tools/prices.py turns them into bars.
 *
 * @param quality from 0 to {@link #MAX_BARS}, or {@link #UNCHANGED}
 * @param load from 0 to {@link #MAX_BARS}
 */
record Effect(int quality, int load) {
	static final int MAX_BARS = 5;
	/** In place of a quality that is always the same. */
	static final int UNCHANGED = -1;

	/**
	 * @param key of the option, like in the language files
	 * @return null if it changes neither the picture nor the load
	 */
	static Effect of(String key, Object value) {
		return switch (key) {
			case "renderDistance" -> new Effect(level(value, 1, 5, 10, 20, 40), level(value, 1, 8, 16, 32, 64));
			case "horizon" -> new Effect(level(value, 1, 5, 7, 9, 11), level(value, 1, 9, 13));
			case "horizonDetail" -> new Effect(level(value, 1, 3, 5, 6, 8), level(value, 1, 4, 7));
			case "horizonPlants" -> value.equals(0) ? new Effect(0, 0) : new Effect(level(value, 1, 16, 32, 48, 64), 2);
			case "horizonTextures" -> new Effect(value.equals(true) ? MAX_BARS : 2, 1);
			case "horizonHaze", "horizonHazeStart", "horizonColor", "horizonBrightness", "horizonWarmth", "horizonReflections",
					"horizonClearness" ->
				new Effect(UNCHANGED, 1);
			case "horizonWaves" -> new Effect(value.equals(0) ? 1 : MAX_BARS, value.equals(0) ? 0 : 1);
			case "horizonWaveSize", "horizonWaveSpeed" -> new Effect(UNCHANGED, 1);
			case "horizonPace" -> new Effect(UNCHANGED, level(value, 0, 0, 1, 2, 2));
			case "simulationDistance" -> new Effect(UNCHANGED, level(value, 1, 8, 12, 17, 24));
			case "entityDistance" -> new Effect(level(value, 1, 3, 4, 6, 8), level(value, 1, 3, 4, 6, 12));
			case "clouds" -> value == CloudStatus.OFF ? new Effect(0, 0) : new Effect(value == CloudStatus.FAST ? 3 : MAX_BARS, 1);
			case "graphics" -> ofGraphics((GraphicsPreset) value);
			case "leaves" -> value.equals(false) ? new Effect(2, 1) : new Effect(MAX_BARS, 4);
			case "rainReach" -> new Effect(level(value, 1, 5, 7, 9, 10), level(value, 1, 6, 9));
			case "smoothLight" -> new Effect(value.equals(true) ? MAX_BARS : 1, 1);
			case "biomeBlend" -> new Effect(level(value, 0, 1, 1, 2, 3), 1);
			case "mipmaps" -> new Effect(level(value, 0, 1, 2, 3, 4), 1);
			case "leafDistance" -> new Effect(level(value, 0, 1, 5, 9, 17), level(value, 0, 1, 4, 10));
			case "grassDistance" -> value.equals(0) ? new Effect(0, 0) : new Effect(level(value, 1, 4, 8, 12, 17), 1);
			case "shaderResolution" -> new Effect(level(value, 0, 60, 75, 85, 100), level(value, 0, 55, 55, 65, 80));
			case "shadowDistance" ->
				value.equals(0) ? new Effect(0, 0) : new Effect(level(value, 1, 3, 6, 10, 16), level(value, 1, 1, 5, 12));
			case "nearbyThings" -> new Effect(level(value, 0, 35, 55, 75, 100), level(value, 0, 30, 40, 50));
			case "framerate" -> new Effect(level(value, 1, 4, 6, 9, 14), level(value, 1, 6, 12, 18, 26));
			case "fogStart" -> new Effect(level(value, 0, 25, 50, 75, 100), 1);
			case "beaconHeight" -> new Effect(level(value, 0, 64, 128, 256, 512), 1);
			case "particles" -> ofParticles((ParticleStatus) value);
			case "preset" -> ofPreset((Preset) value);
			case "atmosphere" -> value.equals(Atmosphere.NONE) ? new Effect(0, 0)
					: value.equals(Atmosphere.SOFT) ? new Effect(4, 5) : new Effect(MAX_BARS, 5);
			case "sunlight", "cloudShade", "sunHaze", "waterMirror", "glowingSea", "plantSway", "bloom", "auroras" ->
				value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 4);
			case "vividness" -> value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 3);
			case "heldLight", "waterWaves" -> value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 1);
			case "living" ->
				value.equals(Living.NONE) ? new Effect(0, 0) : value.equals(Living.SOME) ? new Effect(3, 1) : new Effect(MAX_BARS, 2);
			case "fallingLeaves", "fireflies", "blockPieces" ->
				value.equals(0) ? new Effect(0, 0) : new Effect(level(value, 1, 50, 100, 150, 200), 1);
			case "livingAmount" -> new Effect(level(value, 0, 50, 75, 100, 150), 1);
			case "livingReach" -> new Effect(level(value, 0, 24, 32, 48, 64), 1);
			case "leafRest" -> new Effect(UNCHANGED, 1);
			case "nightEyes", "cameraLean", "softLanding", "crosshair" -> value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 1);
			case "idleBreath" -> value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 2);
			// Only while there is little health left
			case "lowHealth" -> value.equals(0) ? new Effect(0, 0) : new Effect(UNCHANGED, 3);
			// They only skip what nobody sees
			case "renderer", "batching" -> new Effect(UNCHANGED, value.equals(true) ? 1 : 5);
			case "hiddenMobs" -> new Effect(UNCHANGED, value.equals(true) ? 1 : 3);
			default -> ofToggle(key, value);
		};
	}

	/** @return null for a mix of the player's own */
	private static Effect ofGraphics(GraphicsPreset graphics) {
		return switch (graphics) {
			case FAST -> new Effect(2, 1);
			case FANCY -> new Effect(4, 4);
			case FABULOUS -> new Effect(MAX_BARS, 5);
			case CUSTOM -> null;
		};
	}

	private static Effect ofParticles(ParticleStatus particles) {
		return switch (particles) {
			case MINIMAL -> new Effect(1, 1);
			case DECREASED -> new Effect(3, 1);
			case ALL -> new Effect(MAX_BARS, 2);
		};
	}

	/** @return null for a mix of the player's own, which nobody has measured */
	private static Effect ofPreset(Preset preset) {
		return switch (preset) {
			case OWN -> null;
			case POTATO -> new Effect(1, 1);
			case TOASTER -> new Effect(2, 1);
			case INTEGRATED -> new Effect(3, 2);
			case MINECRAFT -> new Effect(4, 3);
			case DEDICATED -> new Effect(MAX_BARS, 5);
		};
	}

	/** What is off is not to be seen and costs nothing. */
	private static Effect ofToggle(String key, Object value) {
		int load = switch (key) {
			case "fog", "stars", "animations", "vignette", "skyColors", "biomeColors", "rainSplashes", "playerNames", "itemFrameNames",
					"movingWater", "movingLava", "movingFire", "movingPortals", "movingSculk", "movingBlocks", "movingPistons",
					"breakingBlocks", "brokenBlocks", "gustyRain", "roofDrops", "fineSplashes", "waterCrowns", "boatWaves", "waterfallMist",
					"pollen", "moths", "fireSparks", "caveDust", "lavaBubbles", "driftingSand", "oreGlints", "portalMotes", "mobPieces",
					"swingingDoors",
					"swayingLanterns", "flatItems", "mixesBorder" ->
				1;
			case "sky", "sun", "moon", "paintings", "beaconBeams", "enchantingBooks" -> 2;
			case "rain", "armorStands", "entityShadows", "anyParticles" -> 3;
			case "itemFrames", "explores", "shadesHorizon", "horizonShadows" -> 4;
			default -> 0;
		};
		if (load == 0) {
			return null;
		}
		return value.equals(true) ? new Effect(MAX_BARS, load) : new Effect(0, 0);
	}

	/** One bar up to the second bound, two from there on, and so on. */
	private static int level(Object value, int... bounds) {
		int level = 0;
		for (int bound : bounds) {
			level += (Integer) value >= bound ? 1 : 0;
		}
		return Math.max(1, level);
	}

	/** @return how many rows of bars it has: one for the load, and one for the quality if that changes */
	int rows() {
		return quality == UNCHANGED ? 1 : 2;
	}

	/** What the narrator says instead of showing bars. */
	String narration() {
		return (quality == UNCHANGED ? "" : Words.of("effect.spoken", Words.of("effect.quality"), quality, MAX_BARS) + " ")
				+ Words.of("effect.spoken", Words.of("effect.load"), load, MAX_BARS);
	}
}
