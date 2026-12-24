package de.raindancer118.damascium.batch;

import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/**
 * What a block entity drew, seen from its own corner.
 *
 * @param strips null if it has to be drawn anew every time
 * @param cloth the part of a banner that moves, or null
 * @param generation of {@link StaticBlockEntities} in which it was made
 */
public record Recording(BlockEntityRenderer<?> renderer, Look look, Strip[] strips, BannerCloth cloth, int generation) {
	/** Everything that the picture of a block entity follows from. The same again means the same picture. */
	static final class Look {
		/** The moment in which it was last compared with the block, see {@link StaticBlockEntities#beginFrame}. */
		int checkedAt;
		private Object state;
		private Object first;
		private Object second;
		private long bits;

		/** @return true, so that callers can end with it */
		boolean set(Object state, Object first, Object second, long bits) {
			this.state = state;
			this.first = first;
			this.second = second;
			this.bits = bits;
			return true;
		}

		boolean isLike(Look other) {
			return state == other.state && bits == other.bits && Objects.equals(first, other.first) && Objects.equals(second, other.second);
		}

		Look copy() {
			var copy = new Look();
			copy.set(state, first, second, bits);
			return copy;
		}
	}

	/**
	 * What went into one buffer: first the parts, as {@link PartBatch} writes them, then the vertices.
	 *
	 * @param solid whether these are opaque parts of a type that blends
	 */
	public record Strip(RenderType type, boolean solid, int[] parts, int[] faces, int[] vertices, int vertexCount) {}

	/** Something that keeps its recording. Implemented by {@code BlockEntity}. */
	public interface Holder {
		/** @return null if there is none yet */
		Recording damascium$recording();

		void damascium$setRecording(Recording recording);
	}
}
