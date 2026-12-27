package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

/** The kinds of terrain, in drawing order. Strings of traps still have one of their own. */
final class Layer {
	/** Each quad says it itself. */
	static final int OWN = -1;
	static final int SOLID = 0;
	static final int CUTOUT = 1;
	static final int TRANSLUCENT = 2;
	static final int COUNT = 4;
	/** Layers drawn front to back, with depth writes and without blending. */
	static final int OPAQUE = 2;

	private Layer() {}

	static int of(ChunkSectionLayer layer) {
		return switch (layer) {
			case SOLID -> SOLID;
			case CUTOUT -> CUTOUT;
			case TRANSLUCENT -> TRANSLUCENT;
			case TRIPWIRE -> 3;
		};
	}
}
