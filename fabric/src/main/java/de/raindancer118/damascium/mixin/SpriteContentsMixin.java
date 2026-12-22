package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.Opacity;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both kinds of animation end up here for every new picture. */
@Mixin(SpriteContents.class)
abstract class SpriteContentsMixin implements Opacity.Known {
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
		if (Opacity.hasHoles((SpriteContents) (Object) this)) {
			Engine.texturesChanged();
		}
	}
}
