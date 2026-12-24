package de.raindancer118.damascium.duel;

import java.util.List;

/** A place in the air where {@link Switches} and {@link Prices} put what they need. */
final class Garden {
	private static final String THERE = "execute positioned 1300 200 1000 run ";

	private Garden() {}

	/** @param command with places relative to the garden, like ~1 ~ ~5 */
	static void command(String command) {
		Duel.command(THERE + command);
	}

	/** Nothing changes by itself any more, at noon and without a cloud. */
	static void calmDown() {
		for (var rule : List.of("doDaylightCycle", "doWeatherCycle", "doMobSpawning", "doFireTick")) {
			command("gamerule " + rule + " false");
		}
		command("gamerule randomTickSpeed 0");
		command("time set 6000");
		command("weather clear");
		command("gamemode creative @a");
	}
}
