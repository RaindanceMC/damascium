package de.raindancer118.damascium;

/** Every optimisation can be switched while the game runs, which is how the benchmark proves it changes no pixel. */
public final class Toggles {
	private static final boolean ON = !Boolean.getBoolean("damascium.off");

	/** Draws LODs with one loop of our own and leaves out faces that point away. */
	public static volatile boolean lodCulling = ON;
	/** Lights each LOD pixel once, after vanilla terrain has covered what it covers. */
	public static volatile boolean lodDeferred = ON;
	/** Does not shade LOD water that is fully faded out. Read when a shader pack loads. */
	public static volatile boolean lodWater = ON;
	/** Skips block entities that are out of view or draw nothing. */
	public static volatile boolean blockEntityCulling = ON;

	private Toggles() {
	}
}
