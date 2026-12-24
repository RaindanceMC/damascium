package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Takes whole body parts besides single vertices. Implemented by {@code BufferBuilder} and {@link CutoutConsumer}. */
public interface PartSink {
	/**
	 * Without this call all parts are refused. Only for those who also call {@link #damascium$drawParts} or
	 * {@link #damascium$takePartBatch} at the end.
	 *
	 * @param strict whether the order of everything in it matters, and not only within one thing
	 * @param solid whether the parts are known to be opaque, even if the type blends
	 */
	void damascium$enableParts(RenderType type, boolean strict, boolean solid);

	/** Has to be called before an entity or block entity draws, also if it is the same as before. */
	void damascium$beginThing(int thing);

	/**
	 * @param sprite the texture within an atlas, or null if the part has a texture of its own
	 * @return false if the vertices have to be written one by one
	 */
	boolean damascium$add(PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite);

	/** @return whether parts may still be added for this thing */
	boolean damascium$canAddParts();

	/** Repeats what was recorded, moved to another place. */
	void damascium$append(Recording.Strip strip, float x, float y, float z);

	/** @return the parts added so far, which are not drawn then. Null if there are none. */
	PartBatch damascium$takePartBatch();

	/** Draws the parts. They come before the vertices. */
	void damascium$drawParts();
}
