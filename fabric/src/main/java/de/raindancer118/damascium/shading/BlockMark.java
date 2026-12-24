package de.raindancer118.damascium.shading;

/**
 * What only shader packs want to know about a quad, in one number: the block's id plus one in 15 bits, whether it is a liquid, where in the
 * section the block is with 4 bits per axis, and how much light it gives.
 */
public final class BlockMark {
	/** Reads it in a shader: mc_Entity, and at_midBlock of a corner that is here in its section. */
	public static final String DECODE = """
			vec4 iris_blockOf(uint mark) { return vec4(float(int(mark & 0x7FFFu) - 1), (mark & 0x8000u) != 0u ? 1.0 : -1.0, 0.0, 1.0); }
			vec4 iris_middleOf(uint mark, vec3 here) {
				vec3 middle = vec3((mark >> 16) & 15u, (mark >> 20) & 15u, (mark >> 24) & 15u) + 0.5;
				return vec4((middle - here) * 64.0, float(mark >> 28));
			}
			""";
	private static final int ID_MASK = 0x7FFF;
	private static final int LIQUID_BIT = 1 << 15;
	private static final int X_SHIFT = 16;
	private static final int Y_SHIFT = 20;
	private static final int Z_SHIFT = 24;
	private static final int EMISSION_SHIFT = 28;

	private BlockMark() {}

	/**
	 * Everything that does not depend on the place.
	 * @param id the number that the pack gives to the block, negative for none
	 */
	public static int of(int id, boolean isLiquid, int emission) {
		int number = id < 0 || id >= ID_MASK ? 0 : id + 1;
		return number | (isLiquid ? LIQUID_BIT : 0) | emission << EMISSION_SHIFT;
	}

	/** Adds where the block is in its section. */
	public static int at(int mark, int x, int y, int z) {
		return mark | x << X_SHIFT | y << Y_SHIFT | z << Z_SHIFT;
	}
}
