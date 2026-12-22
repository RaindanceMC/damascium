package de.raindancer118.damascium.batch;

import net.minecraft.client.renderer.RenderType;

/**
 * What a block drew, seen from its own corner.
 *
 * @param strips null if it has to be drawn anew every time
 */
public record Recording(Look look, Strip[] strips, int generation) {
	/** Everything the picture of a block follows from. The same again means the same picture. */
	public record Look(Object state, Object first, Object second, long more) {
	}

	/**
	 * What went into one buffer: first the parts, as {@link Parts} writes them, then the vertices.
	 *
	 * @param solid whether it is among the opaque parts of a type that blends
	 */
	public record Strip(RenderType type, boolean solid, int[] parts, int[] faces, int[] vertices, int vertexCount) {
	}

	/** Whatever can remember one */
	public interface Holder {
		Recording damascium$recording();

		void damascium$remember(Recording recording);
	}
}
