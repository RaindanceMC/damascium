package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.AtlasSizes;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes how large an atlas is, packs ask for that. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@Inject(method = "upload", at = @At("TAIL"))
	private void damascium$measure(SpriteLoader.Preparations stitched, CallbackInfo ci) {
		AtlasSizes.stitched(((TextureAtlas) (Object) this).getId(), stitched.width(), stitched.height(),
				stitched.mipLevel() + 1);
	}
}
