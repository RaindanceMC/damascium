package de.raindancer118.damascium;

/** Plugins cannot change the classes of Minecraft, mods can. */
public final class ForeignMixins {
	private ForeignMixins() {}

	public static boolean isChanged(Class<?> type, String method) {
		return false;
	}
}
