package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.pipeline.RenderTarget;

/** A {@link RenderTarget} that says which one of all textures it draws into. */
public interface Renewed {
	/** @return a number that no other textures had before. Drivers give the numbers of deleted textures to new ones */
	int damascium$textures();
}
