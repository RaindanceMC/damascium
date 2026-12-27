package de.raindancer118.damascium.mixin.render;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.engine.TextureHoles;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes for each moving texture whether something can be seen through it, see {@link TextureHoles}. */
@Mixin(SpriteContents.class)
abstract class SpriteContentsMixin {
	@Shadow
	@Final
	private NativeImage originalImage;

	@Inject(method = "createAnimationState", at = @At("RETURN"))
	private void damascium$lookForHoles(CallbackInfoReturnable<SpriteContents.AnimationState> result) {
		if (result.getReturnValue() != null) {
			((TextureHoles) result.getReturnValue()).damascium$setHoles(TextureHoles.areIn(originalImage));
		}
	}
}
