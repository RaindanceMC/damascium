package de.raindancer118.damascium.paper;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/**
 * What stands in config.yml.
 *
 * @param distance in chunks
 * @param worlds the same for some of them, by name or key
 * @param bytesPerSecond for each player, 0 for as many as possible
 * @param compressesOnce whether a packet for several players is compressed once
 */
record Settings(int distance, Map<String, Integer> worlds, long bytesPerSecond, boolean compressesOnce) {
	/** Nobody can set more in Damascium. */
	static final int FARTHEST = 1024;
	private static final int CHUNK = 16;
	private static final int KILOBYTE = 1000;
	private static final int USUAL_KILOBYTES = 2000;

	static Settings of(ConfigurationSection file) {
		var worlds = new HashMap<String, Integer>();
		var own = file.getConfigurationSection("worlds");
		if (own != null) {
			own.getKeys(false).forEach(world -> worlds.put(world, distance(own.getInt(world, FARTHEST))));
		}
		return new Settings(distance(file.getInt("distance", FARTHEST)), Map.copyOf(worlds),
				Math.max(0, file.getLong("kilobytes-per-second", USUAL_KILOBYTES)) * KILOBYTE, file.getBoolean("compress-once", true));
	}

	private static int distance(int chunks) {
		return Math.clamp(chunks, 0, FARTHEST);
	}

	/** @return in blocks, 0 if there is no distant land */
	int reach(String name, String key) {
		return CHUNK * worlds.getOrDefault(key, worlds.getOrDefault(name, distance));
	}
}
