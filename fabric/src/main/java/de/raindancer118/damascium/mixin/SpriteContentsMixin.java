package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.AnimatedTextures;
import de.raindancer118.damascium.engine.SpriteOpacity;
import de.raindancer118.damascium.shading.SurfaceMaps;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both kinds of animation end up here for every new picture. */
@Mixin(SpriteContents.class)
abstract class SpriteContentsMixin implements SpriteOpacity.Known {
	@Unique
	private int damascium$leastAlpha = -1;

	@Override
	public int damascium$leastAlpha() {
		return damascium$leastAlpha;
	}

	@Override
	public void damascium$leastAlpha(int alpha) {
		damascium$leastAlpha = alpha;
	}

	@Inject(method = "upload", at = @At("HEAD"))
	private void damascium$upload(int x, int y, int fromX, int fromY, NativeImage[] images, CallbackInfo ci) {
		if (SpriteOpacity.hasHoles((SpriteContents) (Object) this)) {
			Engine.texturesChanged();
		}
		var contents = (SpriteContents) (Object) this;
		if (images == contents.byMipLevel) {
			SurfaceMaps.moved(contents, fromX, fromY);
		}
	}

	@WrapOperation(method = "upload", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;upload(IIIIIIIZZ)V"))
	private void damascium$collect(NativeImage image, int level, int x, int y, int fromX, int fromY, int width, int height, boolean mipmap,
			boolean close, Operation<Void> original) {
		if (close || !AnimatedTextures.takes(image, level, x, y, fromX, fromY, width, height, mipmap)) {
			original.call(image, level, x, y, fromX, fromY, width, height, mipmap, close);
		}
	}
}
