package de.raindancer118.damascium.shading;

import net.minecraft.client.renderer.fog.FogData;

/** Where the fog of this picture begins and ends. Until 26.1 Minecraft writes it into a buffer and forgets it. */
public final class LastFog {
	/** Only complete once the terrain is drawn. */
	public static FogData known;

	private LastFog() {}
}
