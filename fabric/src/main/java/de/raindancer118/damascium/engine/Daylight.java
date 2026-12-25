package de.raindancer118.damascium.engine;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The light that falls from the sky, for the {@link Mood} without a shader pack. All of it depends on nothing but how far the day is, the
 * moon and the weather.
 */
final class Daylight {
	/** Around noon, close to the horizon, and by night. What the light adds to a surface that faces it, and what is left of others. */
	private static final Vector3f NOON = new Vector3f(0.42F, 0.37F, 0.27F);
	private static final Vector3f LOW = new Vector3f(0.92F, 0.50F, 0.14F);
	private static final Vector3f MOON = new Vector3f(0.10F, 0.13F, 0.18F);
	private static final Vector3f NOON_SHADE = new Vector3f(0.77F, 0.83F, 0.93F);
	private static final Vector3f LOW_SHADE = new Vector3f(0.72F, 0.72F, 0.86F);
	private static final Vector3f NIGHT_SHADE = new Vector3f(0.88F, 0.92F, 0.98F);
	/** The air in front of the sun. */
	private static final Vector3f LOW_GLOW = new Vector3f(0.62F, 0.31F, 0.06F);
	private static final Vector3f NOON_GLOW = new Vector3f(0.05F, 0.045F, 0.03F);
	private static final Vector3f NIGHT_GLOW = new Vector3f(0.02F, 0.03F, 0.05F);
	private static final Vector3f NOON_TINT = new Vector3f(1.02F, 1.0F, 0.97F);
	private static final Vector3f LOW_TINT = new Vector3f(1.07F, 0.98F, 0.86F);
	private static final Vector3f NIGHT_TINT = new Vector3f(0.95F, 0.98F, 1.05F);
	/** The part of the sunlight that heavy clouds keep. */
	private static final float LOST_IN_RAIN = 0.85F;

	/** Where the light comes from. */
	final Vector3f at = new Vector3f(0, 1, 0);
	/** What it adds where it falls. */
	final Vector3f color = new Vector3f();
	/** What is left where it does not. */
	final Vector3f shade = new Vector3f(1);
	final Vector3f glow = new Vector3f();
	/** What everything under the sky is multiplied with, wherever it faces. */
	final Vector3f tint = new Vector3f(1);
	/** From 0 for a sun right at the horizon to 1. */
	float strength;
	/** From 0 at noon to 1 for a low sun. */
	float warmth;
	boolean isNight;
	/** How much mist there is, 1 for a usual day. */
	float mist;

	/**
	 * @param angle of the sun from right above, a whole turn is 2 π
	 * @param moon how bright it is, 0 to 1
	 * @param rain from 0 to 1
	 */
	void set(float angle, float moon, float rain) {
		float height = Mth.cos(angle);
		isNight = height < 0;
		// It rises in the east, where x grows
		at.set(-Mth.sin(angle), height, 0);
		if (isNight) {
			at.negate();
		}
		float clear = 1 - LOST_IN_RAIN * rain;
		strength = smooth(0, 0.16F, at.y) * clear;
		warmth = 1 - smooth(0.12F, 0.75F, at.y);
		if (isNight) {
			color.set(MOON).mul(strength * moon);
			shade.set(NIGHT_SHADE);
			glow.set(NIGHT_GLOW).mul(strength * moon);
			tint.set(1).lerp(NIGHT_TINT, smooth(0, 0.16F, at.y));
		} else {
			color.set(NOON).lerp(LOW, warmth).mul(strength);
			tint.set(1).lerp(new Vector3f(NOON_TINT).lerp(LOW_TINT, warmth), strength);
			// Without the sun there is only the blue of the sky, and that is the same for all sides
			shade.set(NIGHT_SHADE).lerp(new Vector3f(NOON_SHADE).lerp(LOW_SHADE, warmth), strength);
			glow.set(NOON_GLOW).lerp(LOW_GLOW, warmth * warmth).mul(smooth(0, 0.06F, at.y) * clear);
		}
		boolean isMorning = at.x > 0 != isNight;
		mist = 1 + (isMorning ? 1.6F : 0.3F) * warmth + 1.5F * rain;
	}

	static float smooth(float from, float to, float value) {
		float part = Math.clamp((value - from) / (to - from), 0, 1);
		return part * part * (3 - 2 * part);
	}

	/** @param share how much of what was asked for: 0 leaves everything as Minecraft has it */
	static Vector3f share(Vector3f factor, float share, Vector3f to) {
		return to.set(1).lerp(factor, share).max(new Vector3f());
	}
}
