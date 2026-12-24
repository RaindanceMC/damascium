package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that a font has new textures, they may get the numbers of old ones. */
@Mixin(FontSet.class)
abstract class FontSetMixin {
	@Inject(method = "resetTextures", at = @At("HEAD"))
	private void damascium$forget(CallbackInfo ci) {
		Shading.forget();
	}
}
