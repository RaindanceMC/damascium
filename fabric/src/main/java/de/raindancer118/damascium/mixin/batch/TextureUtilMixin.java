package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import de.raindancer118.damascium.batch.CutoutTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link CutoutTextures} when a texture gets its size. */
@Mixin(TextureUtil.class)
abstract class TextureUtilMixin {
	@Inject(method = "prepareImage(Lcom/mojang/blaze3d/platform/NativeImage$InternalGlFormat;IIII)V", at = @At("TAIL"))
	private static void damascium$prepared(NativeImage.InternalGlFormat format, int texture, int levels, int width, int height,
			CallbackInfo ci) {
		CutoutTextures.prepared(texture);
	}
}
