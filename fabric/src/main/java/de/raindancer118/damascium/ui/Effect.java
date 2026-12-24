package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Preset;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.ParticleStatus;

/**
 * How good the picture gets with a value and how much work it is, as a number of bars.
 * The load is measured, docs/LOAD.md has the times and tools/prices.py turns them into bars.
 */
record Effect(int quality, int load) {
	static final int MOST = 5;
	/** In place of a quality that is always the same */
	static final int NONE = -1;

	/**
	 * @param key like in the language files.
	 * @return null if it changes neither
	 */
	static Effect of(String key, Object value) {
		return switch (key) {
			case "renderDistance" -> new Effect(level(value, 1, 5, 10, 20, 40), level(value, 1, 8, 16, 32, 64));
			case "simulationDistance" -> new Effect(NONE, level(value, 1, 8, 12, 17, 24));
			case "entityDistance" -> new Effect(level(value, 1, 3, 4, 6, 8), level(value, 1, 3, 4, 6, 12));
			case "clouds" -> value == CloudStatus.OFF ? new Effect(0, 0) : new Effect(value == CloudStatus.FAST ? 3 : MOST, 1);
			case "graphics" ->
				value == GraphicsStatus.FAST ? new Effect(2, 1) : value == GraphicsStatus.FANCY ? new Effect(4, 4) : new Effect(MOST, 5);
			case "leaves" -> value.equals(1) ? new Effect(2, 1) : new Effect(MOST, 4);
			case "rainReach" -> value.equals(1) ? new Effect(2, 1) : new Effect(MOST, 3);
			case "smoothLight" -> new Effect(value.equals(true) ? MOST : 1, 1);
			case "biomeBlend" -> new Effect(level(value, 0, 1, 1, 2, 3), 1);
			case "mipmaps" -> new Effect(level(value, 0, 1, 2, 3, 4), 1);
			case "leafDistance" -> new Effect(level(value, 0, 1, 5, 9, 17), level(value, 0, 1, 4, 10));
			case "shaderResolution" -> new Effect(level(value, 0, 60, 75, 85, 100), level(value, 0, 55, 55, 65, 80));
			case "shadowDistance" ->
				value.equals(0) ? new Effect(0, 0) : new Effect(level(value, 1, 3, 6, 10, 16), level(value, 1, 1, 5, 12));
			case "nearbyThings" -> new Effect(level(value, 0, 35, 55, 75, 100), level(value, 0, 30, 40, 50));
			case "framerate" -> new Effect(level(value, 1, 4, 6, 9, 14), level(value, 1, 6, 12, 18, 26));
			case "fogStart" -> new Effect(level(value, 0, 25, 50, 75, 100), 1);
			case "beaconHeight" -> new Effect(level(value, 0, 64, 128, 256, 512), 1);
			case "particles" -> value == ParticleStatus.MINIMAL ? new Effect(1, 1)
					: value == ParticleStatus.DECREASED ? new Effect(3, 1) : new Effect(MOST, 2);
			case "preset" -> value.equals(Preset.MINECRAFT) ? new Effect(MOST, 4)
					: value.equals(Preset.BALANCED) ? new Effect(4, 3) : value.equals(Preset.FASTEST) ? new Effect(1, 1) : null;
			// They only skip what nobody sees
			case "renderer", "batching" -> new Effect(NONE, value.equals(true) ? 1 : 5);
			case "hiddenMobs" -> new Effect(NONE, value.equals(true) ? 1 : 3);
			default -> toggle(key, value);
		};
	}

	private static Effect toggle(String key, Object value) {
		int load = switch (key) {
			case "fog", "stars", "animations", "vignette", "skyColors", "biomeColors", "rainSplashes", "playerNames", "itemFrameNames",
					"movingWater", "movingLava", "movingFire", "movingPortals", "movingSculk", "movingBlocks", "movingPistons",
					"breakingBlocks", "brokenBlocks" ->
				1;
			case "sky", "sun", "moon", "paintings", "beaconBeams", "enchantingBooks" -> 2;
			case "rain", "armorStands", "entityShadows", "anyParticles" -> 3;
			case "itemFrames" -> 4;
			default -> 0;
		};
		return load == 0 ? null : value.equals(true) ? new Effect(MOST, load) : new Effect(0, 0);
	}

	/** One bar up to the second bound, two from there on, and so on. */
	private static int level(Object value, int... from) {
		int level = 0;
		for (int bound : from) {
			level += (Integer) value >= bound ? 1 : 0;
		}
		return Math.max(1, level);
	}

	String spoken() {
		return (quality == NONE ? "" : Words.of("effect.spoken", Words.of("effect.quality"), quality, MOST) + " ")
				+ Words.of("effect.spoken", Words.of("effect.load"), load, MOST);
	}
}
