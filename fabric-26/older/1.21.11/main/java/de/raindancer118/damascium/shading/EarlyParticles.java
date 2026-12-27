package de.raindancer118.damascium.shading;

/** Until 26.1 Minecraft draws all particles after the terrain that light shines through. With a pack some of them come before. */
public final class EarlyParticles {
	/** Whether it is their turn right now. */
	public static boolean areDrawn;

	private EarlyParticles() {}
}
