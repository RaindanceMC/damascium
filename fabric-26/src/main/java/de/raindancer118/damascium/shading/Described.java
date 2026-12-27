package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import it.unimi.dsi.fastutil.objects.Object2IntMap;

/** A pipeline of the graphics card that still knows what it was made from. */
public interface Described {
	/** @return null if Minecraft made it for itself */
	RenderPipeline damascium$description();

	/** @return the numbers of its buffers and textures by name */
	Object2IntMap<String> damascium$places();

	/** @param places as in {@link #damascium$places} */
	void damascium$describe(RenderPipeline description, Object2IntMap<String> places);
}
