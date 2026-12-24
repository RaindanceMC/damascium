package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Takes whole body parts besides single vertices. */
public interface PartSink {
	/**
	 * @param strict whether the order of everything in it matters, not only within one thing
	 * @param solid whether the parts are known to be opaque, even if the type blends
	 */
	void damascium$accept(RenderType type, boolean strict, boolean solid);

	/** Another entity or block draws from now on, or the same again. */
	void damascium$enter(int thing);

	/** @return false if the vertices have to be written one by one */
	boolean damascium$add(PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite);

	/** Whether parts may still be added for this thing */
	boolean damascium$takesParts();

	/** Repeats what was recorded, moved to another place. */
	void damascium$append(Recording.Strip strip, float x, float y, float z);

	/** @return the parts added so far, which are not drawn then. null if there are none */
	PartBatch damascium$giveParts();

	/** Draws the parts. They come before the vertices. */
	void damascium$drawParts();
}
