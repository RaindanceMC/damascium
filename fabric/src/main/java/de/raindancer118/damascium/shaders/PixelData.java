package de.raindancer118.damascium.shaders;

import java.util.Locale;
import java.util.Map;

/**
 * How the pixels of a raw texture or an image lie in memory.
 *
 * @param format GL_RGBA and so on
 * @param type GL_UNSIGNED_BYTE and so on
 * @param bytes the size of one pixel
 */
public record PixelData(int format, int type, int bytes) {
	private record Layout(int id, int channels) {}

	/** Packed types hold a whole pixel, their size counts once. */
	private record Type(int id, int bytes, boolean packed) {}

	private static final Map<String, Layout> LAYOUTS = Map.ofEntries(Map.entry("RED", new Layout(0x1903, 1)),
			Map.entry("RG", new Layout(0x8227, 2)), Map.entry("RGB", new Layout(0x1907, 3)), Map.entry("BGR", new Layout(0x80E0, 3)),
			Map.entry("RGBA", new Layout(0x1908, 4)), Map.entry("BGRA", new Layout(0x80E1, 4)),
			Map.entry("RED_INTEGER", new Layout(0x8D94, 1)), Map.entry("RG_INTEGER", new Layout(0x8228, 2)),
			Map.entry("RGB_INTEGER", new Layout(0x8D98, 3)), Map.entry("BGR_INTEGER", new Layout(0x8D9A, 3)),
			Map.entry("RGBA_INTEGER", new Layout(0x8D99, 4)), Map.entry("BGRA_INTEGER", new Layout(0x8D9B, 4)));
	private static final Map<String, Type> TYPES = Map.ofEntries(Map.entry("BYTE", new Type(0x1400, 1, false)),
			Map.entry("UNSIGNED_BYTE", new Type(0x1401, 1, false)), Map.entry("SHORT", new Type(0x1402, 2, false)),
			Map.entry("UNSIGNED_SHORT", new Type(0x1403, 2, false)), Map.entry("INT", new Type(0x1404, 4, false)),
			Map.entry("UNSIGNED_INT", new Type(0x1405, 4, false)), Map.entry("FLOAT", new Type(0x1406, 4, false)),
			Map.entry("HALF_FLOAT", new Type(0x140B, 2, false)), Map.entry("UNSIGNED_BYTE_3_3_2", new Type(0x8032, 1, true)),
			Map.entry("UNSIGNED_BYTE_2_3_3_REV", new Type(0x8362, 1, true)), Map.entry("UNSIGNED_SHORT_5_6_5", new Type(0x8363, 2, true)),
			Map.entry("UNSIGNED_SHORT_5_6_5_REV", new Type(0x8364, 2, true)),
			Map.entry("UNSIGNED_SHORT_4_4_4_4", new Type(0x8033, 2, true)),
			Map.entry("UNSIGNED_SHORT_4_4_4_4_REV", new Type(0x8365, 2, true)),
			Map.entry("UNSIGNED_SHORT_5_5_5_1", new Type(0x8034, 2, true)),
			Map.entry("UNSIGNED_SHORT_1_5_5_5_REV", new Type(0x8366, 2, true)),
			Map.entry("UNSIGNED_INT_8_8_8_8", new Type(0x8035, 4, true)),
			Map.entry("UNSIGNED_INT_8_8_8_8_REV", new Type(0x8367, 4, true)),
			Map.entry("UNSIGNED_INT_10_10_10_2", new Type(0x8036, 4, true)),
			Map.entry("UNSIGNED_INT_2_10_10_10_REV", new Type(0x8368, 4, true)),
			Map.entry("UNSIGNED_INT_10F_11F_11F_REV", new Type(0x8C3B, 4, true)),
			Map.entry("UNSIGNED_INT_5_9_9_9_REV", new Type(0x8C3E, 4, true)));

	/** Or null if one of the names does not exist. */
	static PixelData of(String format, String type) {
		var layout = LAYOUTS.get(format.toUpperCase(Locale.ROOT));
		var kind = TYPES.get(type.toUpperCase(Locale.ROOT));
		return layout == null || kind == null ? null
				: new PixelData(layout.id, kind.id, kind.packed ? kind.bytes : kind.bytes * layout.channels);
	}
}
