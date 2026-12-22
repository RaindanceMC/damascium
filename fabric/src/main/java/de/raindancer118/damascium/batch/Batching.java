package de.raindancer118.damascium.batch;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** A buffer source that can collect draws for a while. Outside of that it works like Minecraft's. */
public interface Batching {
	/** For buffers that nobody taught to collect, because this part of the mod is off or another mod does it. */
	Batching NOTHING = new Batching() {
		@Override
		public void damascium$begin() {
		}

		@Override
		public void damascium$next() {
		}

		@Override
		public boolean damascium$collects() {
			return false;
		}

		@Override
		public PartSink damascium$sink(RenderType type, boolean solid) {
			return null;
		}

		@Override
		public void damascium$end() {
		}
	};

	static Batching of(MultiBufferSource buffers) {
		return buffers instanceof Batching batching ? batching : NOTHING;
	}

	void damascium$begin();

	/** Another entity or block entity draws from now on. Only what a single one draws has to stay in its order. */
	void damascium$next();

	boolean damascium$collects();

	/** @return where things of this type go, or the solid parts of a type that blends. null if those cannot be told apart now */
	PartSink damascium$sink(RenderType type, boolean solid);

	/** Draws what is left. */
	void damascium$end();
}
