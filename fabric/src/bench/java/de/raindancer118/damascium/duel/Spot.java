package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * A place in the world and how to look at it. Its name also says what {@link Stage} puts there.
 *
 * @param height above the ground, or the height itself after an equals sign
 * @param speed in blocks per second for a flight straight ahead, otherwise 0
 */
record Spot(String name, double x, double z, String height, float yaw, float pitch, double speed) {
	/** The stage stands this far in front of the player, who looks north. */
	private static final int TO_STAGE_BLOCKS = 14;

	/** @return those of the file that -Dduel.spots names, one per line: name x z height yaw pitch [speed] */
	static List<Spot> all() {
		try {
			return Files.readAllLines(Path.of(System.getProperty("duel.spots"))).stream().map(String::strip)
					.filter(line -> !line.isEmpty() && !line.startsWith("#")).map(Spot::parse).toList();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static Spot parse(String line) {
		var parts = line.split("\\s+");
		return new Spot(parts[0], Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), parts[3], Float.parseFloat(parts[4]),
				Float.parseFloat(parts[5]), parts.length > 6 ? Double.parseDouble(parts[6]) : 0);
	}

	boolean isFlight() {
		return speed > 0;
	}

	Spot withSpeed(double speed) {
		return new Spot(name, x, z, height, yaw, pitch, speed);
	}

	int blockX() {
		return (int) x;
	}

	int blockZ() {
		return (int) z;
	}

	int stageZ() {
		return blockZ() - TO_STAGE_BLOCKS;
	}
}
