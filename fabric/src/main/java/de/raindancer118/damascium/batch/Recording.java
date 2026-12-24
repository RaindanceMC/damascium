package de.raindancer118.damascium.batch;

import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/**
 * What a block drew, seen from its own corner.
 *
 * @param strips null if it has to be drawn anew every time
 * @param cloth what moves on it, or null
 */
public record Recording(BlockEntityRenderer<?> renderer, Look look, Strip[] strips, BannerCloth cloth, int generation) {
	/** Everything the picture of a block follows from. The same again means the same picture. */
	static final class Look {
		/** When it was last compared with the block, see {@link StaticBlockEntities#look}. */
		int seen;
		private Object state;
		private Object first;
		private Object second;
		private long more;

		/** @return true, because there is something to see */
		boolean set(Object state, Object first, Object second, long more) {
			this.state = state;
			this.first = first;
			this.second = second;
			this.more = more;
			return true;
		}

		boolean isLike(Look other) {
			return state == other.state && more == other.more && Objects.equals(first, other.first) && Objects.equals(second, other.second);
		}

		Look copy() {
			var copy = new Look();
			copy.set(state, first, second, more);
			return copy;
		}
	}

	/**
	 * What went into one buffer: first the parts, as {@link PartBatch} writes them, then the vertices.
	 *
	 * @param solid whether these are parts of a type that blends which count as solid
	 */
	public record Strip(RenderType type, boolean solid, int[] parts, int[] faces, int[] vertices, int vertexCount) {
	}

	/** Whatever can remember one */
	public interface Holder {
		Recording damascium$recording();

		void damascium$remember(Recording recording);
	}
}
