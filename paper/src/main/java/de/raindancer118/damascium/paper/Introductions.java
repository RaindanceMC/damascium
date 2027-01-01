package de.raindancer118.damascium.paper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who has been told that this server has distant land. Damascium reads that from the name of the server, which everybody can see on the
 * debug screen. So players without mods never get another name, and the others only keep it if they ask for distant land. For several
 * threads.
 */
final class Introductions {
	private final Map<UUID, Boolean> hasAsked = new ConcurrentHashMap<>();

	/**
	 * @param brand what the player's game calls itself, may be null
	 * @return whether the player gets the other name
	 */
	boolean begin(UUID player, String brand) {
		boolean hasMods = brand != null && (brand.contains("fabric") || brand.contains("neoforge") || brand.contains("quilt"));
		if (hasMods) {
			hasAsked.put(player, false);
		} else {
			hasAsked.remove(player);
		}
		return hasMods;
	}

	void asked(UUID player) {
		hasAsked.put(player, true);
	}

	/** @return whether the player knows the other name, but has never asked */
	boolean isOpen(UUID player) {
		return Boolean.FALSE.equals(hasAsked.get(player));
	}

	/** @return whether the player has to get the usual name again */
	boolean takeBack(UUID player) {
		return hasAsked.remove(player, false);
	}

	void end(UUID player) {
		hasAsked.remove(player);
	}

	/** @return how many have asked */
	int players() {
		return (int) hasAsked.values().stream().filter(asked -> asked).count();
	}
}
