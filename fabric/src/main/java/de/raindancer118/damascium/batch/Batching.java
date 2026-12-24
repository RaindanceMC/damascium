package de.raindancer118.damascium.batch;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * A source of buffers that can collect draws for a while. The rest of the time it works like Minecraft's. Implemented by
 * {@code BufferSource}.
 */
public interface Batching {
	/** For sources that cannot collect, because this part of the mod is off or the source belongs to another mod. */
	Batching NOTHING = new Batching() {
		@Override
		public void damascium$begin() {}

		@Override
		public void damascium$next() {}

		@Override
		public boolean damascium$collects() {
			return false;
		}

		@Override
		public PartSink damascium$sink(RenderType type, boolean solid) {
			return null;
		}

		@Override
		public void damascium$end() {}
	};

	static Batching of(MultiBufferSource buffers) {
		return buffers instanceof Batching batching ? batching : NOTHING;
	}

	/** Collects from now on. */
	void damascium$begin();

	/** Has to be called before the next entity or block entity draws. Only what a single one draws has to stay in its order. */
	void damascium$next();

	boolean damascium$collects();

	/**
	 * @param solid whether the things are the opaque parts of a type that blends
	 * @return where things of this type go, or null if the opaque parts cannot be told apart now
	 */
	PartSink damascium$sink(RenderType type, boolean solid);

	/** Draws what is left, and collects no more. */
	void damascium$end();
}
