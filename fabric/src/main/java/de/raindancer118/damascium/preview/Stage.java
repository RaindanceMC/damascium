package de.raindancer118.damascium.preview;

/** What the preview looks like while somebody looks at a setting that cannot be seen on a sunny afternoon. */
public enum Stage {
	DAY(11_500, 0), NIGHT(22_700, 0), RAIN(9_000, 1);

	final long time;
	final float rain;

	Stage(long time, float rain) {
		this.time = time;
		this.rain = rain;
	}

	/** @param key of a setting, like in the language files */
	public static Stage of(String key) {
		return switch (key) {
			case "moon", "stars" -> NIGHT;
			case "rain", "rainReach", "rainSplashes" -> RAIN;
			default -> DAY;
		};
	}
}
