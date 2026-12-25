package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.Keys;
import net.minecraft.client.Minecraft;

/** Brings things closer as long as its key is held. The wheel changes by how much. */
public final class Zoom {
	private static final double FIRST = 4;
	private static final double LEAST = 1.25;
	private static final double MOST = 60;
	private static final double PER_NOTCH = 1.2;
	/** After this time two thirds of the way are done. */
	private static final double SECONDS = 0.07;
	/** This close nobody sees a difference any more. */
	private static final double CLOSE = 0.001;

	private static double wanted = FIRST;
	private static double now = 1;
	private static long last;

	private Zoom() {}

	public static boolean isHeld() {
		return Settings.get().zoom && Keys.isZooming() && Minecraft.getInstance().screen == null;
	}

	/** To be called once in each picture, before anybody asks for the field of view. */
	public static void next() {
		long time = System.nanoTime();
		double target = isHeld() ? wanted : 1;
		if (now == 1 && target == 1) {
			// The next time begins as always
			wanted = FIRST;
		} else {
			now = closer(now, target, (time - last) / 1e9);
		}
		last = time;
	}

	/** How many times larger things are, 1 without any zoom. */
	public static double factor() {
		return now;
	}

	/** @return the field of view in degrees that is left of a wider one */
	public static double narrower(double degrees) {
		return now == 1 ? degrees : narrower(degrees, now);
	}

	static double narrower(double degrees, double factor) {
		return 2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(degrees) / 2) / factor));
	}

	/**
	 * Goes from one factor to another so that each moment looks as fast as the one before.
	 *
	 * @param seconds since the last step
	 */
	static double closer(double from, double to, double seconds) {
		double left = Math.log(to / from) * Math.exp(-seconds / SECONDS);
		return Math.abs(left) < CLOSE ? to : to / Math.exp(left);
	}

	/** @return whether the wheel was for the zoom */
	public static boolean scroll(double notches) {
		if (!isHeld()) {
			return false;
		}
		wanted = changed(wanted, notches);
		return true;
	}

	static double changed(double factor, double notches) {
		return Math.clamp(factor * Math.pow(PER_NOTCH, notches), LEAST, MOST);
	}
}
