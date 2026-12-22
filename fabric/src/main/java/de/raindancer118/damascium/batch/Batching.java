package de.raindancer118.damascium.batch;

import net.minecraft.client.renderer.RenderType;

/** A buffer source that can collect draws for a while. Outside of that it works like Minecraft's. */
public interface Batching {
	void damascium$begin();

	void damascium$next();

	boolean damascium$collects();

	/** @return where things of this type go, or the solid parts of a type that blends. null if those cannot be told apart now */
	PartSink damascium$sink(RenderType type, boolean solid);

	/** Draws what is left. */
	void damascium$end();
}
