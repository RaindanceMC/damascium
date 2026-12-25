package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.engine.AnimatedTextures;
import de.raindancer118.damascium.engine.Mood;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Collects the animated textures of an atlas during a tick, so that {@link AnimatedTextures} can upload all of them at once. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@Inject(
			method = "upload",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/TextureUtil;prepareImage(IIII)V", shift = At.Shift.AFTER))
	private void damascium$create(SpriteLoader.Preparations stitched, CallbackInfo ci) {
		Mood.forget();
		AnimatedTextures.create(stitched.mipLevel(), stitched.width(), stitched.height());
	}

	@WrapMethod(method = "cycleAnimationFrames")
	private void damascium$together(Operation<Void> original) {
		AnimatedTextures.begin(((TextureAtlas) (Object) this).getId());
		try {
			original.call();
		} finally {
			AnimatedTextures.end();
		}
	}
}
