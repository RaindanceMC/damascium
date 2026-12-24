package de.raindancer118.damascium.batch;

/** Parts of models that are not Minecraft's own. They may move, hide or draw themselves whenever they like, without any block saying so. */
public final class ModdedParts {
	/** Models are also made by the threads that load them. */
	public static volatile boolean present;

	private ModdedParts() {
	}
}
