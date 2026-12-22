package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.RenderType;

/** The kinds of terrain, in drawing order. */
final class Layer {
	static final int SOLID = 0;
	static final int MIPPED = 1;
	static final int CUTOUT = 2;
	static final int TRANSLUCENT = 3;
	static final int TRIPWIRE = 4;
	static final int COUNT = 5;
	/** Layers drawn front to back, with depth writes and without blending. */
	static final int OPAQUE = 3;

	private Layer() {
	}

	static int of(RenderType type) {
		if (type == RenderType.solid()) {
			return SOLID;
		}
		if (type == RenderType.cutoutMipped()) {
			return MIPPED;
		}
		if (type == RenderType.cutout()) {
			return CUTOUT;
		}
		return type == RenderType.tripwire() ? TRIPWIRE : TRANSLUCENT;
	}
}
