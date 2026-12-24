package de.raindancer118.damascium.models;

import java.util.Locale;

/** What expressions can change around an entity. The offsets are in blocks and added to Minecraft's. */
public enum EntityOffsets {
	SHADOW_SIZE, SHADOW_OPACITY, SHADOW_OFFSET_X, SHADOW_OFFSET_Z, LEASH_OFFSET_X, LEASH_OFFSET_Y, LEASH_OFFSET_Z;

	static EntityOffsets of(String name) {
		for (var around : values()) {
			if (around.name().toLowerCase(Locale.ROOT).equals(name)) {
				return around;
			}
		}
		return null;
	}
}
