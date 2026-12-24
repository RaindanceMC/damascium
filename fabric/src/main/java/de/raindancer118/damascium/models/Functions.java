package de.raindancer118.damascium.models;

import org.slf4j.LoggerFactory;

/** The functions of the expressions, each called like there. They run some hundred times per mob and frame. */
public final class Functions {
	private static final double TURNS_HALF = 1 / Math.PI;
	private static final double RADIANS = Math.PI / 180;
	private static final double DEGREES = 180 / Math.PI;

	private Functions() {}

	/** Right to nine digits, and several times as fast as Math.sin. */
	public static double sin(double x) {
		double half = Math.rint(x * TURNS_HALF);
		double r = x - half * Math.PI;
		double s = r * r;
		double y = r * (1 + s
				* (-1 / 6.0 + s * (1 / 120.0 + s * (-1 / 5040.0 + s * (1 / 362880.0 + s * (-1 / 39916800.0 + s * (1 / 6227020800.0)))))));
		return ((long) half & 1) == 0 ? y : -y;
	}

	public static double cos(double x) {
		return sin(x + Math.PI / 2);
	}

	public static double tan(double x) {
		return Math.tan(x);
	}

	/** Slightly too large happens when something was rounded. */
	public static double asin(double x) {
		return Math.asin(Math.max(-1, Math.min(1, x)));
	}

	public static double acos(double x) {
		return Math.acos(Math.max(-1, Math.min(1, x)));
	}

	public static double atan(double x) {
		return Math.atan(x);
	}

	public static double atan2(double y, double x) {
		return Math.atan2(y, x);
	}

	public static double torad(double x) {
		return x * RADIANS;
	}

	public static double todeg(double x) {
		return x * DEGREES;
	}

	public static double min(double x, double y) {
		return Math.min(x, y);
	}

	public static double max(double x, double y) {
		return Math.max(x, y);
	}

	public static double clamp(double x, double min, double max) {
		return x < min ? min : Math.min(x, max);
	}

	public static double abs(double x) {
		return Math.abs(x);
	}

	public static double floor(double x) {
		return Math.floor(x);
	}

	public static double ceil(double x) {
		return Math.ceil(x);
	}

	public static double exp(double x) {
		return Math.exp(x);
	}

	public static double frac(double x) {
		return x - Math.floor(x);
	}

	public static double log(double x) {
		return Math.log(x);
	}

	public static double pow(double x, double y) {
		return Math.pow(x, y);
	}

	public static double round(double x) {
		return Math.floor(x + 0.5);
	}

	public static double signum(double x) {
		return Math.signum(x);
	}

	public static double sqrt(double x) {
		return Math.sqrt(x);
	}

	/** Like %, which goes through the slowest instruction of the processor. */
	public static double rest(double x, double y) {
		double times = x / y;
		return x - (times < 0 ? Math.ceil(times) : Math.floor(times)) * y;
	}

	public static double fmod(double x, double y) {
		return x - Math.floor(x / y) * y;
	}

	public static double lerp(double k, double x, double y) {
		return x + k * (y - x);
	}

	/** @return from 0 to 1, always the same for the same seed */
	public static double random(double seed) {
		long bits = Double.doubleToRawLongBits(seed + 0.0) + 0x9E3779B97F4A7C15L;
		bits = (bits ^ bits >>> 30) * 0xBF58476D1CE4E5B9L;
		bits = (bits ^ bits >>> 27) * 0x94D049BB133111EBL;
		return ((bits ^ bits >>> 31) >>> 11) * 0x1.0p-53;
	}

	/** @return another one every time */
	public static double chance() {
		return Math.random();
	}

	public static boolean between(double x, double min, double max) {
		return x >= min && x <= max;
	}

	public static boolean equals(double x, double y, double margin) {
		return Math.abs(x - y) <= margin;
	}

	public static double print(double id, double every, double x) {
		if (every <= 1 || EntityMoment.frame % (int) every == 0) {
			LoggerFactory.getLogger("Damascium").info("print({}) {}", (long) id, x);
		}
		return x;
	}

	public static boolean printb(double id, double every, boolean x) {
		print(id, every, x ? 1 : 0);
		return x;
	}

	/**
	 * Called for every number that is written somewhere. A part at no place at all would take the whole mob with it, and an entity would
	 * never forget such a number.
	 */
	public static double sane(double x) {
		return Math.abs(x) <= Float.MAX_VALUE ? x : 0;
	}
}
