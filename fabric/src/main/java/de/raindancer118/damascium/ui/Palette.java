package de.raindancer118.damascium.ui;

/** Colours of all screens. Everything that loads is red, from cold to freshly struck, and everything to click on is steel. */
final class Palette {
	static final int TRANSPARENT = 0;
	static final int GROUND = 0xFF161616;
	static final int SURFACE = 0xFF202020;
	static final int RAISED = 0xFF2A2A2A;
	static final int LINE = 0xFF393939;
	static final int LINE_STRONG = 0xFF6E6E6E;
	static final int TEXT = 0xFFF2F2F2;
	static final int TEXT_SOFT = 0xFFB7B7B7;
	static final int TEXT_FAINT = 0xFF898989;
	static final int STEEL = 0xFFC3C7CE;
	static final int ON_STEEL = 0xFF101214;
	static final int EMBER = 0xFFE0553A;
	static final int EMBER_COLD = 0xFF6E2417;
	static final int EMBER_FRESH = 0xFFFF7859;
	/** From light to heavy work. */
	static final int[] LOAD_BARS = {0xFF6BB26E, 0xFFA5B955, 0xFFE0B843, 0xFFE28B3D, 0xFFDC4A3A};

	private Palette() {}

	/** @param share of {@code to}, everything below 0 and above 1 counts as that */
	static int mix(int from, int to, float share) {
		float t = Math.clamp(share, 0, 1);
		int result = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int a = from >>> shift & 0xFF;
			int b = to >>> shift & 0xFF;
			result |= Math.round(a + (b - a) * t) << shift;
		}
		return result;
	}

	/** Multiplies the opacity of a colour with this one. */
	static int fade(int color, float opacity) {
		return color & 0xFFFFFF | Math.round((color >>> 24) * Math.clamp(opacity, 0, 1)) << 24;
	}
}
