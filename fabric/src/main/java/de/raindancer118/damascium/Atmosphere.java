package de.raindancer118.damascium;

import java.util.Arrays;
import java.util.List;

/**
 * What the light, the air and the wind do without a shader pack, set at once. A mix that is none of the constants is one, too. The numbers
 * are percent, but for {@code heldLight}, which counts from nothing over hands to everything, and {@code auroras}, from nowhere over cold
 * places to everywhere. Read before the game has started, so nothing of Minecraft may be named here.
 */
public record Atmosphere(int sunlight, int cloudShade, int sunHaze, int waterMirror, int glowingSea, int plantSway, int heldLight,
		int vividness, int bloom,
		int auroras) {
	public static final Atmosphere NONE = new Atmosphere(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
	/** Close to what Minecraft looks like. */
	public static final Atmosphere SOFT = new Atmosphere(60, 60, 60, 80, 0, 60, 0, 30, 0, 1);
	public static final Atmosphere FULL = new Atmosphere(100, 100, 100, 100, 100, 100, 2, 60, 100, 1);

	private static final List<String> NAMES = Arrays.stream(Atmosphere.class.getRecordComponents()).map(part -> part.getName()).toList();

	public static Atmosphere of(Settings settings) {
		return new Atmosphere(settings.sunlight, settings.cloudShade, settings.sunHaze, settings.waterMirror, settings.glowingSea,
				settings.plantSway,
				settings.heldLight, settings.vividness, settings.bloom, settings.auroras);
	}

	public void apply(Settings settings) {
		settings.sunlight = sunlight;
		settings.cloudShade = cloudShade;
		settings.sunHaze = sunHaze;
		settings.waterMirror = waterMirror;
		settings.glowingSea = glowingSea;
		settings.plantSway = plantSway;
		settings.heldLight = heldLight;
		settings.vividness = vividness;
		settings.bloom = bloom;
		settings.auroras = auroras;
	}

	/** @param name as in {@link #names} */
	Object value(String name) {
		try {
			return Atmosphere.class.getMethod(name).invoke(this);
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalArgumentException(name, impossible);
		}
	}

	/** Of all of it, as it is called in the settings. */
	public static List<String> names() {
		return NAMES;
	}
}
