package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Takes a picture with each setting of far terrain at a coast and in the hills behind it: SETTINGS=horizon=128 tools/duel.sh far-looks
 * damascium -Dduel.show=true -Dduel.land=true, with PACK= for those that need a shader pack.
 * {@code -Dduel.land=horizonHaze:50,explores:true} only looks at these, {@code -Dduel.land=around} at none of them but into all directions,
 * and {@code -Dduel.land=hurry} at chunks that were only there for a moment.
 */
final class FarLooks {
	/** Nothing at all shows what the rest differs from. */
	private static final List<String> ALL = List.of("", "horizonHaze:0", "horizonHaze:50", "horizonHaze:200", "horizonHazeStart:0",
			"horizonHazeStart:4", "horizonHazeStart:64", "horizonColor:0", "horizonColor:200", "horizonBrightness:50",
			"horizonBrightness:150",
			"horizonWarmth:-100", "horizonWarmth:100", "horizonReflections:0", "horizonReflections:200", "horizonClearness:0",
			"horizonClearness:200", "horizonWaves:100", "horizonWaves:200", "horizonPlants:0", "horizonTextures:false",
			"horizonShadows:false",
			"mixesBorder:false",
			"shadesHorizon:false");
	private static final List<String> PLACES = List.of("coast 0 0 25 -45 10", "hills 1300 1000 25 135 8");
	private static final double SECONDS = 0.6;
	/** For what makes the pack start anew, or all tiles. */
	private static final double LONGER = 12;
	private static final int DIRECTIONS = 36;
	private static final int HOPS = 12;

	private FarLooks() {}

	static void plan(Minecraft game) {
		String wanted = System.getProperty("duel.land");
		if (wanted.equals("hurry")) {
			hurry(game);
			return;
		}
		boolean isAround = wanted.equals("around");
		var looks = wanted.equals("true") ? ALL : List.of(wanted.split(","));
		Show.step(1, () -> {
			Garden.calmDown();
			game.options.pauseOnLostFocus = false;
			game.options.renderDistance().set(8);
			game.options.broadcastOptions();
			game.options.hideGui = true;
		});
		for (var place : PLACES) {
			var words = place.split(" ");
			var there = "execute positioned " + words[1] + " 0 " + words[2];
			Show.step(6, () -> Duel.command(there + " run tp @a ~ 250 ~"));
			Show.step(6, () -> Duel.command(there + " positioned over motion_blocking run tp @a ~ ~" + words[3] + " ~ " + words[4] + " "
					+ words[5]));
			Show.await(() -> !game.levelRenderer.getSectionStatistics().contains("more to come"));
			Show.step(1, () -> {});
			if (isAround) {
				lookAround(words[0]);
				continue;
			}
			for (var look : looks) {
				take(words[0], look);
			}
		}
	}

	/** Leaves again and again while the chunks around are still on their way, and then looks back at where they were. */
	private static void hurry(Minecraft game) {
		Show.step(1, () -> {
			game.options.pauseOnLostFocus = false;
			game.options.renderDistance().set(8);
			game.options.broadcastOptions();
			game.options.hideGui = true;
		});
		for (int i = 0; i < HOPS; i++) {
			int place = 120 * i;
			Show.step(0.7, () -> Duel.command("tp @a " + place + " 130 " + place + " -45 20"));
		}
		Show.step(8, () -> Duel.command("tp @a -300 230 -300 -45 25"));
		Show.await(() -> !game.levelRenderer.getSectionStatistics().contains("more to come"));
		Show.step(0.5, () -> {});
		Show.step(0.1, () -> Output.screenshot("hurry"));
		Show.step(12, () -> Duel.command("tp @a -20 160 -20 -45 25"));
		Show.step(0.1, () -> Output.screenshot("hurry-closer"));
	}

	private static void lookAround(String place) {
		for (int i = 0; i < DIRECTIONS; i++) {
			int number = i;
			// Not whole degrees, or two directions would show the same edges
			Show.step(0.3, () -> Duel.command("execute as @a at @s run tp @s ~ ~ ~ " + (number * 360 / DIRECTIONS - 179.6) + " 12"));
			Show.step(0.1, () -> Output.screenshot(place + "-around-" + number));
		}
	}

	private static void take(String place, String look) {
		var parts = look.split(":");
		if (parts.length < 2) {
			Show.step(0.1, () -> Output.screenshot(place + "-usual"));
			return;
		}
		double seconds = parts[0].equals("shadesHorizon") || parts[0].equals("horizonError") ? LONGER : SECONDS;
		Show.step(seconds, () -> Switches.set(parts[0], valueOf(parts[1])));
		Show.step(seconds, () -> {
			Output.screenshot(place + "-" + look.replace(':', '-'));
			Switches.reset(parts[0]);
		});
	}

	static Object valueOf(String text) {
		return text.equals("true") || text.equals("false") ? (Object) Boolean.valueOf(text) : Integer.valueOf(text);
	}

	/** What each of them costs, at both ends of its slider. */
	static void planPrices(Settings own) {
		var game = Minecraft.getInstance();
		Show.step(6, () -> {
			game.options.renderDistance().set(8);
			Duel.command("execute positioned 0 0 0 positioned over motion_blocking run tp @a ~ ~25 ~ -45 10");
		});
		Show.await(() -> !game.levelRenderer.getSectionStatistics().contains("more to come"));
		Prices.compare("shadesHorizon", false, value -> own.shadesHorizon = value, true);
		Prices.compareSlowly("horizonError", value -> own.horizonError = value, 1, 2, 3, 5, 8);
		Show.step(9, () -> own.horizonError = 3);
		Prices.compare("horizonPlants", false, value -> own.horizonPlants = value, 0, 16, 32, 48, Settings.ALL_PLANTS);
		Prices.compare("horizonTextures", false, value -> own.horizonTextures = value, false, true);
		Prices.compare("horizonHaze", false, value -> own.horizonHaze = value, 0, 200, 100);
		Prices.compare("horizonHazeStart", false, value -> own.horizonHazeStart = value, 0, Settings.BEHIND_CHUNKS);
		Prices.compare("horizonColor", false, value -> own.horizonColor = value, 0, 200, 100);
		Prices.compare("horizonReflections", false, value -> own.horizonReflections = value, 0, 200, 100);
		Prices.compare("horizonClearness", false, value -> own.horizonClearness = value, 0, 200, 100);
		Prices.compare("horizonWaves", false, value -> own.horizonWaves = value, 100, 200, 0);
		Prices.compare("horizonShadows", false, value -> own.horizonShadows = value, false, true);
		Prices.compare("mixesBorder", false, value -> own.mixesBorder = value, false, true);
	}
}
