package de.raindancer118.damascium.engine;

/** Who works out the light of blocks. NeoForge has its own way. */
final class Lighting {
	private Lighting() {}

	static BlockLight of(QuadShading shades) {
		return new BlockLight(shades);
	}
}
