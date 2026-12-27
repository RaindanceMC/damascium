package de.raindancer118.damascium.mixin.preview;

import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever has the chunks of the world built again means those of the preview as well. */
@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
	@Inject(method = "allChanged", at = @At("HEAD"))
	private void damascium$rebuildPreview(CallbackInfo ci) {
		Preview.rebuild();
	}
}
