package de.raindancer118.damascium.platform;

import java.io.InputStream;
import net.minecraft.client.Minecraft;

/** What the game itself brings along, whatever resource packs there are. */
public final class GameFiles {
	private GameFiles() {}

	/**
	 * @param path as in the jar
	 * @return null if there is no such file
	 */
	public static InputStream open(String path) {
		return Minecraft.class.getResourceAsStream("/" + path);
	}
}
