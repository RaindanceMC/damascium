package de.raindancer118.damascium.shading;

/**
 * What only shader packs want to know about a quad, in one number: the block's id plus one in 15 bits, whether it is a
 * liquid, where in the section the block is with 4 bits per axis, and how much light it gives.
 */
public final class BlockMark {
	/** Reads it in a shader: mc_Entity, and at_midBlock of a corner that is here in its section */
	public static final String DECODE = """
			vec4 iris_blockOf(uint mark) { return vec4(float(int(mark & 0x7FFFu) - 1), (mark & 0x8000u) != 0u ? 1.0 : -1.0, 0.0, 1.0); }
			vec4 iris_middleOf(uint mark, vec3 here) {
				vec3 middle = vec3((mark >> 16) & 15u, (mark >> 20) & 15u, (mark >> 24) & 15u) + 0.5;
				return vec4((middle - here) * 64.0, float(mark >> 28));
			}
			""";
	private static final int MOST = 0x7FFF;

	private BlockMark() {}

	/** Everything that does not depend on the place. */
	public static int of(int id, boolean liquid, int emission) {
		return (id < 0 || id >= MOST ? 0 : id + 1) | (liquid ? 1 << 15 : 0) | emission << 28;
	}

	public static int at(int mark, int x, int y, int z) {
		return mark | x << 16 | y << 20 | z << 24;
	}
}
