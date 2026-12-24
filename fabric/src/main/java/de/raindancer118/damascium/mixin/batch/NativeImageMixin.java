package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.batch.CutoutTextures;
import de.raindancer118.damascium.engine.Rain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows each image that goes to the graphics card to {@link CutoutTextures}. */
@Mixin(NativeImage.class)
abstract class NativeImageMixin {
	@Shadow
	@Final
	private NativeImage.Format format;
	@Shadow
	@Final
	private int width;
	@Shadow
	private long pixels;

	@Inject(
			method = "_upload",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;_texSubImage2D(IIIIIIIIJ)V"))
	private void damascium$checkAlpha(int level, int x, int y, int skipX, int skipY, int width, int height, boolean blur, boolean clamp,
			boolean mipmap, boolean close, CallbackInfo ci) {
		boolean readable = level == 0 && format == NativeImage.Format.RGBA;
		int texture = GlStateManager.TEXTURES[GlStateManager.activeTexture].binding;
		Rain.uploaded(texture);
		CutoutTextures.uploaded(texture, readable ? pixels + 4L * ((long) skipY * this.width + skipX) : 0, width, height, this.width);
	}
}
