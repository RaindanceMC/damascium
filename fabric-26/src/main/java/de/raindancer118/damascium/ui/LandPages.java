package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.horizon.Horizon;
import java.util.Arrays;
import java.util.List;

/** The settings for the world beyond the render distance. */
final class LandPages {
	/** In chunks, 0 for off. */
	private static final int[] HORIZONS = {0, 16, 24, 32, 48, 64, 96, 128, 192, 256, 384, 512, 768, Settings.FARTHEST_HORIZON};
	/** Edges are off by one pixel there. */
	private static final int FINEST_HORIZON = 8;
	private static final int PLANTS_STEP_CHUNKS = 8;
	/** In chunks, from very close to very far. */
	private static final int[] HAZE_STARTS = {Settings.BEHIND_CHUNKS, 0, 1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 64, 96, 128, 192, 256, 384,
		512,
		768};

	private LandPages() {}

	static Pages everyday(Settings settings) {
		return new Pages(Words.of("page.land"), "", Icon.LAND, List.of(horizon(settings), List.of(
				Pages.own("horizonHaze", 0, 500, 10, Pages::percentOrOff, () -> settings.horizonHaze, n -> settings.horizonHaze = n),
				Pages.own("horizonHazeStart", 0, HAZE_STARTS.length - 1, 1, LandPages::hazeStart,
						() -> stepOf(HAZE_STARTS, settings.horizonHazeStart), n -> settings.horizonHazeStart = HAZE_STARTS[n])),
				light(settings)));
	}

	/** What shader packs do with it. */
	private static List<Option<?>> light(Settings settings) {
		return List.of(
				Pages.own("shadesHorizon", () -> settings.shadesHorizon, on -> settings.shadesHorizon = on),
				Pages.own("mixesBorder", () -> settings.mixesBorder, on -> settings.mixesBorder = on),
				Pages.own("horizonShadows", () -> settings.horizonShadows, on -> settings.horizonShadows = on),
				Pages.own("horizonReflections", 0, 200, 5, Pages::percentOrOff, () -> settings.horizonReflections,
						n -> settings.horizonReflections = n));
	}

	static Pages advanced(Settings settings) {
		return new Pages(Words.of("page.land"), "", Icon.LAND, List.of(detailOfLand(settings), colorOfLand(settings), farWater(settings)));
	}

	private static List<Option<?>> horizon(Settings settings) {
		return List.of(
				Pages.own("horizon", 0, HORIZONS.length - 1, 1, n -> n == 0 ? Words.of("value.off") : Words.of("unit.chunks", HORIZONS[n]),
						() -> stepOf(HORIZONS, settings.horizon), n -> {
							settings.horizon = HORIZONS[n];
							Horizon.restart();
						}),
				Pages.own("sketches", () -> settings.sketches, on -> {
					settings.sketches = on;
					Horizon.restart();
				}),
				Pages.own("explores", () -> settings.explores, on -> {
					settings.explores = on;
					Horizon.restart();
				}));
	}

	private static List<Option<?>> detailOfLand(Settings settings) {
		return List.of(
				Pages.own("horizonDetail", 1, FINEST_HORIZON, 1, n -> Integer.toString(n), () -> FINEST_HORIZON + 1 - settings.horizonError,
						n -> settings.horizonError = FINEST_HORIZON + 1 - n),
				Pages.own("horizonPlants", 0, Settings.ALL_PLANTS, PLANTS_STEP_CHUNKS,
						n -> n == Settings.ALL_PLANTS ? Words.of("value.everywhere")
								: n == 0 ? Words.of("value.nowhere")
										: Words.of("unit.chunks", n),
						() -> settings.horizonPlants, n -> settings.horizonPlants = n),
				Pages.own("horizonTextures", () -> settings.horizonTextures, on -> settings.horizonTextures = on),
				Pages.own("horizonPace", 0, 2, 1, Pages.oneOf("value.gentle", "value.normal", "value.fast"), () -> settings.horizonPace,
						n -> settings.horizonPace = n));
	}

	private static String hazeStart(int step) {
		int chunks = HAZE_STARTS[step];
		if (chunks == Settings.BEHIND_CHUNKS) {
			return Words.of("value.behindChunks");
		}
		return chunks == 0 ? Words.of("value.atYou") : Words.of("unit.chunks", chunks);
	}

	/** @return the last step that is not farther away, since any number may stand in the file */
	private static int stepOf(int[] steps, int chunks) {
		int step = Arrays.binarySearch(steps, chunks);
		return step < 0 ? -step - 2 : step;
	}

	private static List<Option<?>> colorOfLand(Settings settings) {
		return List.of(
				Pages.own("horizonColor", 0, 200, 5, n -> n + " %", () -> settings.horizonColor, n -> settings.horizonColor = n),
				Pages.own("horizonBrightness", 50, 150, 5, n -> n + " %", () -> settings.horizonBrightness,
						n -> settings.horizonBrightness = n),
				Pages.own("horizonWarmth", -100, 100, 10, n -> n > 0 ? "+" + n + " %" : n + " %", () -> settings.horizonWarmth,
						n -> settings.horizonWarmth = n));
	}

	private static List<Option<?>> farWater(Settings settings) {
		return List.of(
				Pages.own("horizonClearness", 0, 200, 5, n -> n + " %", () -> settings.horizonClearness,
						n -> settings.horizonClearness = n),
				Pages.own("horizonWaves", 0, 200, 5, n -> n == 0 ? Words.of("value.likeNearby") : n + " %", () -> settings.horizonWaves,
						n -> settings.horizonWaves = n),
				Pages.own("horizonWaveSize", 50, 300, 10, n -> n + " %", () -> settings.horizonWaveSize, n -> settings.horizonWaveSize = n),
				Pages.own("horizonWaveSpeed", 0, 300, 10, n -> n + " %", () -> settings.horizonWaveSpeed,
						n -> settings.horizonWaveSpeed = n));
	}
}
