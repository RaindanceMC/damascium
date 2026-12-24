package de.raindancer118.damascium.shaders;

import java.util.Map;

/** How the colors of a program mix with what is already there: the four numbers for glBlendFuncSeparate. */
public record Blend(int source, int target, int sourceAlpha, int targetAlpha) {
	/** Do not blend at all. */
	public static final Blend OFF = new Blend(-1, -1, -1, -1);

	private static final Map<String, Integer> FACTORS = Map.ofEntries(Map.entry("ZERO", 0), Map.entry("ONE", 1),
			Map.entry("SRC_COLOR", 0x300), Map.entry("ONE_MINUS_SRC_COLOR", 0x301), Map.entry("SRC_ALPHA", 0x302),
			Map.entry("ONE_MINUS_SRC_ALPHA", 0x303), Map.entry("DST_ALPHA", 0x304), Map.entry("ONE_MINUS_DST_ALPHA", 0x305),
			Map.entry("DST_COLOR", 0x306), Map.entry("ONE_MINUS_DST_COLOR", 0x307), Map.entry("SRC_ALPHA_SATURATE", 0x308));

	/** "off" or four factors, null for anything else. With two of them alpha is blended like the color. */
	static Blend of(String text) {
		if (text.equals("off")) {
			return OFF;
		}
		String[] names = text.split("\\s+");
		var factors = new Integer[4];
		if (names.length != 2 && names.length != 4) {
			return null;
		}
		for (int i = 0; i < 4; i++) {
			factors[i] = FACTORS.get(names[i % names.length]);
			if (factors[i] == null) {
				return null;
			}
		}
		return new Blend(factors[0], factors[1], factors[2], factors[3]);
	}
}
