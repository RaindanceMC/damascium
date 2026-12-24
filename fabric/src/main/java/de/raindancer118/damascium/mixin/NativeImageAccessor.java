package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The address of the pixels, to read a whole image without a check for every pixel. */
@Mixin(NativeImage.class)
public interface NativeImageAccessor {
	@Accessor("pixels")
	long damascium$pixels();
}
