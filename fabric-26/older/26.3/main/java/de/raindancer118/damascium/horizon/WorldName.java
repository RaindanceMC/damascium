package de.raindancer118.damascium.horizon;

import net.minecraft.client.multiplayer.ClientLevel;

/** Tells the worlds behind the address of one server apart, like a lobby and the survival world of a network. */
final class WorldName {
	private WorldName() {}

	static String of(ClientLevel level) {
		return Long.toHexString(level.getBiomeManager().biomeZoomSeed);
	}
}
