package de.raindancer118.damascium.batch;

/** Knows if there are parts of models that are not Minecraft's own. They may move, hide or draw themselves without any block saying so. */
public final class ModdedParts {
	/** Set by the constructor of such a part, on any thread that loads models. */
	public static volatile boolean present;

	private ModdedParts() {}
}
