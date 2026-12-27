package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** A picture for the graphics card that never changes, like the TextureResources that came with 26.4.1. */
public final class StillTexture extends DynamicTexture {
	private StillTexture(Supplier<String> label, NativeImage image) {
		super(label, image);
	}

	/** @param image is copied, so it can be closed afterwards */
	public static StillTexture from2dImage(Supplier<String> label, NativeImage image) {
		return new StillTexture(label, image);
	}
}
