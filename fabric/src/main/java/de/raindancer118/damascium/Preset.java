package de.raindancer118.damascium;

/**
 * Everything that trades quality of the picture for speed, set at once. A mix that is none of the constants is one, too, so it
 * can be put back after trying them out.
 */
public record Preset(int shaderResolution, int leafDistance, int nearbyThings, int shadowDistance, boolean rain, boolean anyParticles) {
	/** Beyond the farthest render distance. */
	public static final int EVERYWHERE = 33;
	public static final Preset MINECRAFT = new Preset(100, EVERYWHERE, 100, EVERYWHERE, true, true);
	public static final Preset BALANCED = new Preset(100, 6, 75, EVERYWHERE, true, true);
	/** Leaves the item frames: things in them are there to be found. */
	public static final Preset FASTEST = new Preset(65, 0, 50, 4, false, false);

	public static Preset of(Settings settings) {
		return new Preset(settings.shaderResolution, settings.leafDistance, settings.nearbyThings, settings.shadowDistance, settings.rain,
				settings.anyParticles);
	}

	public void apply(Settings settings) {
		settings.shaderResolution = shaderResolution;
		settings.leafDistance = leafDistance;
		settings.nearbyThings = nearbyThings;
		settings.shadowDistance = shadowDistance;
		settings.rain = rain;
		settings.anyParticles = anyParticles;
	}
}
