package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;

/**
 * Which effects of the living world are on, set at once. A mix that is none of the constants is one, too. Read before the game has started,
 * so nothing of Minecraft may be named here.
 */
public record Living(boolean gustyRain, boolean roofDrops, boolean fineSplashes, boolean waterCrowns, boolean boatWaves,
		boolean waterfallMist, int fallingLeaves, boolean pollen, int fireflies, boolean moths, boolean fireSparks, boolean caveDust,
		boolean lavaBubbles, boolean driftingSand, boolean oreGlints, int blockPieces, boolean mobPieces, boolean swingingDoors,
		boolean swayingLanterns, boolean flatItems) {
	/** The usual value of everything that has a slider. */
	public static final int USUAL = 100;

	public static final Living NONE = new Living(false, false, false, false, false, false, 0, false, 0, false, false, false, false, false,
			false, 0, false, false, false, false);
	/** What nobody has to get used to: no motion that Minecraft does not have. */
	public static final Living SOME = new Living(false, true, true, true, true, true, 50, false, USUAL, false, true, false, true, false,
			false, USUAL, false, false, false, false);
	public static final Living ALL = new Living(true, true, true, true, true, true, USUAL, true, USUAL, true, true, true, true, true, true,
			USUAL, true, true, true, true);

	public static Living of(Settings settings) {
		return new Living(settings.gustyRain, settings.roofDrops, settings.fineSplashes, settings.waterCrowns, settings.boatWaves,
				settings.waterfallMist, settings.fallingLeaves, settings.pollen, settings.fireflies, settings.moths, settings.fireSparks,
				settings.caveDust, settings.lavaBubbles, settings.driftingSand, settings.oreGlints, settings.blockPieces,
				settings.mobPieces, settings.swingingDoors, settings.swayingLanterns, settings.flatItems);
	}

	public void apply(Settings settings) {
		settings.gustyRain = gustyRain;
		settings.roofDrops = roofDrops;
		settings.fineSplashes = fineSplashes;
		settings.waterCrowns = waterCrowns;
		settings.boatWaves = boatWaves;
		settings.waterfallMist = waterfallMist;
		settings.fallingLeaves = fallingLeaves;
		settings.pollen = pollen;
		settings.fireflies = fireflies;
		settings.moths = moths;
		settings.fireSparks = fireSparks;
		settings.caveDust = caveDust;
		settings.lavaBubbles = lavaBubbles;
		settings.driftingSand = driftingSand;
		settings.oreGlints = oreGlints;
		settings.blockPieces = blockPieces;
		settings.mobPieces = mobPieces;
		settings.swingingDoors = swingingDoors;
		settings.swayingLanterns = swayingLanterns;
		settings.flatItems = flatItems;
	}

	public static boolean isAnyOn(Settings settings) {
		return !of(settings).equals(NONE);
	}
}
